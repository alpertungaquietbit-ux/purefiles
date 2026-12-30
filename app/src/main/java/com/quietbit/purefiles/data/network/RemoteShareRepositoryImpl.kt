package com.quietbit.purefiles.data.network

import android.util.Xml
import com.quietbit.purefiles.data.local.NetworkProfileDao
import com.quietbit.purefiles.data.local.NetworkProfileEntity
import com.quietbit.purefiles.domain.model.NetworkProfile
import com.quietbit.purefiles.domain.model.RemoteFileItem
import com.quietbit.purefiles.domain.model.RemoteProtocol
import com.quietbit.purefiles.domain.repository.RemoteShareRepository
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.net.URLDecoder
import java.util.Properties
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteShareRepositoryImpl @Inject constructor(
    private val profileDao: NetworkProfileDao,
    private val okHttpClient: OkHttpClient
) : RemoteShareRepository {

    override fun observeProfiles(): Flow<List<NetworkProfile>> =
        profileDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun saveProfile(profile: NetworkProfile): Long =
        withContext(Dispatchers.IO) {
            profileDao.upsert(NetworkProfileEntity.fromDomain(profile))
        }

    override suspend fun deleteProfile(profileId: Long) {
        withContext(Dispatchers.IO) {
            profileDao.deleteById(profileId)
        }
    }

    override suspend fun listRemoteDirectory(
        profile: NetworkProfile,
        relativePath: String
    ): Result<List<RemoteFileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            when (profile.protocol) {
                RemoteProtocol.SMB -> listSmbDirectory(profile, relativePath)
                RemoteProtocol.WEBDAV -> listWebDavDirectory(profile, relativePath)
            }
        }
    }

    override suspend fun downloadRemoteFile(
        profile: NetworkProfile,
        remotePath: String,
        localDestinationDir: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!localDestinationDir.exists()) localDestinationDir.mkdirs()
            val fileName = remotePath.trimEnd('/').substringAfterLast('/')
            val localTarget = File(localDestinationDir, fileName)
            when (profile.protocol) {
                RemoteProtocol.SMB -> {
                    val context = buildSmbContext(profile)
                    val url = buildSmbUrl(profile, remotePath, isDirectory = false)
                    SmbFile(url, context).use { smbFile ->
                        smbFile.inputStream.use { input ->
                            FileOutputStream(localTarget).use { output -> input.copyTo(output) }
                        }
                    }
                }
                RemoteProtocol.WEBDAV -> {
                    val url = buildWebDavUrl(profile, remotePath)
                    val reqBuilder = Request.Builder().url(url).get()
                    applyWebDavAuth(reqBuilder, profile)
                    okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        check(resp.isSuccessful) { "WebDAV download failed: HTTP ${resp.code}" }
                        val body = resp.body ?: error("Empty WebDAV response body")
                        body.byteStream().use { input ->
                            FileOutputStream(localTarget).use { output -> input.copyTo(output) }
                        }
                    }
                }
            }
            localTarget
        }
    }

    override suspend fun uploadLocalFile(
        profile: NetworkProfile,
        localFile: File,
        remoteDirectoryPath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(localFile.exists() && localFile.isFile) { "Local file does not exist" }
            val joinedRemote = listOf(remoteDirectoryPath.trim('/'), localFile.name)
                .filter { it.isNotEmpty() }
                .joinToString("/")
            when (profile.protocol) {
                RemoteProtocol.SMB -> {
                    val context = buildSmbContext(profile)
                    val url = buildSmbUrl(profile, joinedRemote, isDirectory = false)
                    SmbFile(url, context).use { smbFile ->
                        localFile.inputStream().use { input ->
                            smbFile.outputStream.use { output -> input.copyTo(output) }
                        }
                    }
                }
                RemoteProtocol.WEBDAV -> {
                    val url = buildWebDavUrl(profile, joinedRemote)
                    val reqBuilder = Request.Builder()
                        .url(url)
                        .put(localFile.asRequestBody("application/octet-stream".toMediaType()))
                    applyWebDavAuth(reqBuilder, profile)
                    okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        check(resp.isSuccessful) { "WebDAV upload failed: HTTP ${resp.code}" }
                    }
                }
            }
            Unit
        }
    }

    override suspend fun deleteRemoteItem(
        profile: NetworkProfile,
        remotePath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            when (profile.protocol) {
                RemoteProtocol.SMB -> {
                    val context = buildSmbContext(profile)
                    val url = buildSmbUrl(profile, remotePath, isDirectory = false)
                    SmbFile(url, context).use { it.delete() }
                }
                RemoteProtocol.WEBDAV -> {
                    val url = buildWebDavUrl(profile, remotePath)
                    val reqBuilder = Request.Builder().url(url).delete()
                    applyWebDavAuth(reqBuilder, profile)
                    okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        check(resp.isSuccessful) { "WebDAV delete failed: HTTP ${resp.code}" }
                    }
                }
            }
        }
    }

    // ==================== SMB2/SMB3 (jcifs-ng) ====================

    private fun buildSmbContext(profile: NetworkProfile): CIFSContext {
        val props = Properties().apply {
            setProperty("jcifs.smb.client.minVersion", "SMB202")
            setProperty("jcifs.smb.client.maxVersion", "SMB311")
            setProperty("jcifs.smb.client.responseTimeout", "10000")
            setProperty("jcifs.smb.client.connTimeout", "8000")
        }
        val base = BaseContext(PropertyConfiguration(props))
        return if (profile.username.isBlank() && profile.password.isBlank()) {
            base.withAnonymousCredentials()
        } else {
            base.withCredentials(
                NtlmPasswordAuthenticator(
                    "",
                    profile.username,
                    profile.password
                )
            )
        }
    }

    private fun buildSmbUrl(profile: NetworkProfile, relativePath: String, isDirectory: Boolean): String {
        val cleanHost = profile.host.trim().removePrefix("smb://").trim('/')
        val portSegment = if (profile.port > 0 && profile.port != 445) ":${profile.port}" else ""
        val share = profile.shareOrBasePath.trim('/')
        val rel = relativePath.trim('/')
        val path = listOf(share, rel).filter { it.isNotEmpty() }.joinToString("/")
        val suffix = if (isDirectory && !path.endsWith("/")) "/" else ""
        return if (path.isEmpty()) {
            "smb://$cleanHost$portSegment/"
        } else {
            "smb://$cleanHost$portSegment/$path$suffix"
        }
    }

    private fun listSmbDirectory(profile: NetworkProfile, relativePath: String): List<RemoteFileItem> {
        val context = buildSmbContext(profile)
        val url = buildSmbUrl(profile, relativePath, isDirectory = true)
        return SmbFile(url, context).use { dir ->
            val children = dir.listFiles() ?: emptyArray()
            children.mapNotNull { child ->
                val rawName = child.name.trimEnd('/')
                if (rawName.isBlank() || rawName == "." || rawName == "..") return@mapNotNull null
                val itemRel = listOf(relativePath.trim('/'), rawName)
                    .filter { it.isNotEmpty() }
                    .joinToString("/")
                RemoteFileItem(
                    remotePath = itemRel,
                    name = rawName,
                    isDirectory = child.isDirectory,
                    sizeBytes = if (child.isDirectory) 0L else runCatching { child.length() }.getOrDefault(0L),
                    lastModified = runCatching { child.lastModified() }.getOrDefault(0L)
                )
            }.sortedWith(compareByDescending<RemoteFileItem> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    // ==================== WebDAV (OkHttp PROPFIND) ====================

    private fun buildWebDavUrl(profile: NetworkProfile, relativePath: String): String {
        val rawHost = profile.host.trim().trimEnd('/')
        val baseUrl = if (rawHost.startsWith("http://") || rawHost.startsWith("https://")) {
            rawHost
        } else {
            "http://$rawHost:${profile.port}"
        }
        val basePath = profile.shareOrBasePath.trim('/')
        val rel = relativePath.trim('/')
        val fullPath = listOf(basePath, rel).filter { it.isNotEmpty() }.joinToString("/")
        return if (fullPath.isEmpty()) "$baseUrl/" else "$baseUrl/$fullPath"
    }

    private fun applyWebDavAuth(builder: Request.Builder, profile: NetworkProfile) {
        if (profile.username.isNotBlank() || profile.password.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(profile.username, profile.password))
        }
    }

    private fun listWebDavDirectory(profile: NetworkProfile, relativePath: String): List<RemoteFileItem> {
        val targetUrl = buildWebDavUrl(profile, relativePath).trimEnd('/') + "/"
        val propfindXml = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:allprop/></D:propfind>"""
        val reqBuilder = Request.Builder()
            .url(targetUrl)
            .method("PROPFIND", propfindXml.toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .header("Depth", "1")
        applyWebDavAuth(reqBuilder, profile)

        okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            check(resp.isSuccessful || resp.code == 207) {
                "WebDAV PROPFIND failed: HTTP ${resp.code}"
            }
            val xml = resp.body?.string().orEmpty()
            return parseWebDavMultiStatus(xml, relativePath)
        }
    }

    internal fun parseWebDavMultiStatus(xml: String, currentRelPath: String): List<RemoteFileItem> {
        if (xml.isBlank()) return emptyList()
        val results = mutableListOf<RemoteFileItem>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(StringReader(xml))

        var inResponse = false
        var currentHref = ""
        var currentDisplayName = ""
        var isCollection = false
        var contentLength = 0L
        var isFirstResponse = true

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.lowercase()) {
                        "response" -> {
                            inResponse = true
                            currentHref = ""
                            currentDisplayName = ""
                            isCollection = false
                            contentLength = 0L
                        }
                        "href" -> if (inResponse) currentHref = parser.nextText().trim()
                        "displayname" -> if (inResponse) currentDisplayName = parser.nextText().trim()
                        "collection" -> if (inResponse) isCollection = true
                        "getcontentlength" -> if (inResponse) {
                            contentLength = parser.nextText().trim().toLongOrNull() ?: 0L
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.lowercase() == "response" && inResponse) {
                        inResponse = false
                        if (isFirstResponse) {
                            // First DAV:response in Depth:1 is the requested folder itself
                            isFirstResponse = false
                        } else {
                            val decodedHref = runCatching { URLDecoder.decode(currentHref, "UTF-8") }
                                .getOrDefault(currentHref)
                            val fallbackName = decodedHref.trimEnd('/').substringAfterLast('/')
                            val finalName = currentDisplayName.ifBlank { fallbackName }
                            if (finalName.isNotBlank()) {
                                val itemRel = listOf(currentRelPath.trim('/'), finalName)
                                    .filter { it.isNotEmpty() }
                                    .joinToString("/")
                                results.add(
                                    RemoteFileItem(
                                        remotePath = itemRel,
                                        name = finalName,
                                        isDirectory = isCollection || currentHref.endsWith("/"),
                                        sizeBytes = if (isCollection) 0L else contentLength,
                                        lastModified = 0L
                                    )
                                )
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return results.sortedWith(compareByDescending<RemoteFileItem> { it.isDirectory }.thenBy { it.name.lowercase() })
    }
}
