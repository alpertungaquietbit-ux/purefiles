package com.quietbit.purefiles.data.network

import com.quietbit.purefiles.domain.util.BatchRenameEngine
import com.quietbit.purefiles.domain.util.FileFormatters
import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

class PureFilesHttpServer(
    port: Int,
    private val rootDir: File,
    private val pinCode: String?,
    private val onTransferEvent: (String) -> Unit
) : NanoHTTPD(port) {

    private val expectedToken: String? = pinCode?.takeIf { it.isNotBlank() }?.let { sha256("purefiles:$it") }

    override fun serve(session: IHTTPSession): Response {
        return try {
            if (expectedToken != null && !isAuthorized(session)) {
                handleAuth(session)
            } else {
                when (session.method) {
                    Method.POST -> handleUpload(session)
                    Method.GET -> handleGet(session)
                    else -> newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, MIME_PLAINTEXT, "Method Not Allowed")
                }
            }
        } catch (se: SecurityException) {
            newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "Forbidden path")
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Server error: ${e.message}")
        }
    }

    private fun isAuthorized(session: IHTTPSession): Boolean {
        val expected = expectedToken ?: return true
        val cookieToken = session.cookies.read("pf_auth")
        if (cookieToken == expected) return true
        val queryPin = session.parameters["pin"]?.firstOrNull()
        return queryPin != null && sha256("purefiles:$queryPin") == expected
    }

    private fun handleAuth(session: IHTTPSession): Response {
        if (session.method == Method.POST && session.uri == "/auth") {
            val bodyFiles = HashMap<String, String>()
            session.parseBody(bodyFiles)
            val submittedPin = session.parameters["pin"]?.firstOrNull().orEmpty()
            if (expectedToken != null && sha256("purefiles:$submittedPin") == expectedToken) {
                val resp = newFixedLengthResponse(Response.Status.REDIRECT, MIME_HTML, "")
                resp.addHeader("Location", "/")
                resp.addHeader("Set-Cookie", "pf_auth=$expectedToken; Path=/; HttpOnly; SameSite=Strict")
                return resp
            }
            return newFixedLengthResponse(Response.Status.UNAUTHORIZED, MIME_HTML, renderPinPage(error = true))
        }
        return newFixedLengthResponse(Response.Status.OK, MIME_HTML, renderPinPage(error = false))
    }

    private fun handleGet(session: IHTTPSession): Response {
        val relPath = decodeParam(session.parameters["path"]?.firstOrNull().orEmpty())
        val target = resolveInsideRoot(relPath)

        if (session.uri == "/download") {
            if (!target.exists() || !target.isFile) {
                return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "File not found")
            }
            onTransferEvent("↓ ${target.name}")
            val mime = FileFormatters.detectMimeType(target.name)
            val stream = FileInputStream(target)
            val resp = newFixedLengthResponse(Response.Status.OK, mime, stream, target.length())
            val encodedName = URLEncoder.encode(target.name, "UTF-8").replace("+", "%20")
            resp.addHeader("Content-Disposition", "attachment; filename=\"${target.name}\"; filename*=UTF-8''$encodedName")
            return resp
        }

        val browseDir = if (target.exists() && target.isDirectory) target else rootDir
        val browseRel = computeRelativePath(browseDir)
        val response = newFixedLengthResponse(Response.Status.OK, MIME_HTML, renderDirectoryHtml(browseDir, browseRel))
        val queryPin = session.parameters["pin"]?.firstOrNull()
        if (expectedToken != null && queryPin != null && sha256("purefiles:$queryPin") == expectedToken) {
            response.addHeader("Set-Cookie", "pf_auth=$expectedToken; Path=/; HttpOnly; SameSite=Strict")
        }
        return response
    }

    private fun handleUpload(session: IHTTPSession): Response {
        if (session.uri != "/upload") {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Unknown endpoint")
        }
        val tempFiles = HashMap<String, String>()
        session.parseBody(tempFiles)

        val dirRel = decodeParam(session.parameters["dir"]?.firstOrNull().orEmpty())
        val destDir = resolveInsideRoot(dirRel).takeIf { it.exists() && it.isDirectory } ?: rootDir

        val uploadedNames = session.parameters["file"] ?: emptyList()
        val tempFilePath = tempFiles["file"]
        if (tempFilePath != null && uploadedNames.isNotEmpty()) {
            val rawName = File(uploadedNames.first()).name
            val cleanName = BatchRenameEngine.sanitizeFileName(rawName).ifBlank {
                "upload_${System.currentTimeMillis()}"
            }
            val destFile = resolveUniqueFile(destDir, cleanName)
            val tempFile = File(tempFilePath)
            if (tempFile.exists()) {
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                onTransferEvent("↑ ${destFile.name}")
            }
        }

        val redirectPath = URLEncoder.encode(computeRelativePath(destDir), "UTF-8")
        val resp = newFixedLengthResponse(Response.Status.REDIRECT, MIME_HTML, "")
        resp.addHeader("Location", "/?path=$redirectPath")
        return resp
    }

    private fun resolveInsideRoot(relativePath: String): File {
        val canonicalRoot = rootDir.canonicalFile
        val trimmed = relativePath.replace('\\', '/').trim('/')
        if (trimmed.isEmpty()) return canonicalRoot
        val candidate = File(canonicalRoot, trimmed).canonicalFile
        val rootPath = canonicalRoot.path
        if (candidate.path != rootPath && !candidate.path.startsWith(rootPath + File.separator)) {
            throw SecurityException("Directory traversal blocked")
        }
        return candidate
    }

    private fun computeRelativePath(dir: File): String {
        val rootCanonical = rootDir.canonicalPath
        val dirCanonical = dir.canonicalPath
        if (dirCanonical == rootCanonical || !dirCanonical.startsWith(rootCanonical)) return ""
        return dirCanonical.removePrefix(rootCanonical).replace('\\', '/').trim('/')
    }

    private fun resolveUniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$index$ext")
            index++
        }
        return candidate
    }

    private fun renderPinPage(error: Boolean): String {
        val errBanner = if (error) "<p style='color:#f87171;font-weight:600;'>Invalid PIN. Please try again.</p>" else ""
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>PureFiles Wi-Fi Drop — PIN Required</title>
                <style>
                    body { background:#090d10; color:#e5e7eb; font-family:system-ui,-apple-system,sans-serif; display:flex; align-items:center; justify-content:center; min-height:100vh; margin:0; }
                    .card { background:#11181c; border:1px solid #1f2937; border-radius:16px; padding:32px; max-width:360px; width:90%; text-align:center; }
                    h1 { font-size:1.3rem; margin:0 0 8px; color:#2dd4bf; }
                    input { width:100%; box-sizing:border-box; padding:12px; border-radius:10px; border:1px solid #374151; background:#090d10; color:#fff; font-size:1.1rem; text-align:center; margin:16px 0; }
                    button { width:100%; padding:12px; border-radius:10px; border:none; background:#0f766e; color:#fff; font-weight:600; font-size:1rem; cursor:pointer; }
                </style>
            </head>
            <body>
                <div class="card">
                    <h1>PureFiles Wi-Fi Drop</h1>
                    <p style="color:#9ca3af;font-size:0.9rem;">Enter the PIN displayed on your Android device.</p>
                    $errBanner
                    <form method="POST" action="/auth">
                        <input type="password" name="pin" placeholder="PIN" autofocus required />
                        <button type="submit">Unlock</button>
                    </form>
                </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun renderDirectoryHtml(dir: File, relPath: String): String {
        val children = (dir.listFiles() ?: emptyArray())
            .filter { !it.name.startsWith(".") }
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })

        val parentLink = if (relPath.isNotEmpty()) {
            val slash = relPath.lastIndexOf('/')
            val parentRel = if (slash >= 0) relPath.substring(0, slash) else ""
            val encodedParent = URLEncoder.encode(parentRel, "UTF-8")
            """<tr><td colspan="3"><a href="/?path=$encodedParent">⬅ .. (Parent Folder)</a></td></tr>"""
        } else ""

        val rows = children.joinToString("\n") { item ->
            val itemRel = if (relPath.isEmpty()) item.name else "$relPath/${item.name}"
            val encoded = URLEncoder.encode(itemRel, "UTF-8")
            val escapedName = escapeHtml(item.name)
            if (item.isDirectory) {
                """<tr><td>📁 <a href="/?path=$encoded">$escapedName/</a></td><td>Folder</td><td>—</td></tr>"""
            } else {
                val sizeStr = FileFormatters.formatFileSize(item.length())
                """<tr><td>📄 $escapedName</td><td>$sizeStr</td><td><a class="btn" href="/download?path=$encoded">Download</a></td></tr>"""
            }
        }

        val escapedRel = escapeHtml(if (relPath.isEmpty()) "/" else "/$relPath")
        val encodedRel = escapeHtml(relPath)

        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>PureFiles Wi-Fi Drop</title>
                <style>
                    body { background:#090d10; color:#e5e7eb; font-family:system-ui,-apple-system,sans-serif; max-width:900px; margin:0 auto; padding:24px 16px; }
                    header { display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; border-bottom:1px solid #1f2937; padding-bottom:16px; margin-bottom:20px; }
                    h1 { margin:0; font-size:1.4rem; color:#2dd4bf; }
                    .upload-box { background:#11181c; border:1px solid #1f2937; border-radius:12px; padding:16px; margin-bottom:20px; display:flex; gap:12px; flex-wrap:wrap; align-items:center; }
                    table { width:100%; border-collapse:collapse; background:#11181c; border-radius:12px; overflow:hidden; }
                    th, td { text-align:left; padding:12px 16px; border-bottom:1px solid #1f2937; }
                    th { color:#9ca3af; font-size:0.85rem; text-transform:uppercase; }
                    a { color:#5eead4; text-decoration:none; }
                    .btn, button { background:#0f766e; color:#fff; padding:8px 14px; border-radius:8px; border:none; font-weight:600; cursor:pointer; display:inline-block; }
                    footer { margin-top:24px; color:#6b7280; font-size:0.8rem; text-align:center; }
                </style>
            </head>
            <body>
                <header>
                    <div>
                        <h1>PureFiles Wi-Fi Drop</h1>
                        <small style="color:#9ca3af;">Current folder: $escapedRel</small>
                    </div>
                    <small style="color:#9ca3af;">100% Local LAN • Zero Cloud</small>
                </header>
                <form class="upload-box" method="POST" action="/upload?dir=${URLEncoder.encode(relPath, "UTF-8")}" enctype="multipart/form-data">
                    <input type="hidden" name="dir" value="$encodedRel" />
                    <input type="file" name="file" required style="color:#e5e7eb;" />
                    <button type="submit">Upload to Device</button>
                </form>
                <table>
                    <thead><tr><th>Name</th><th>Size</th><th>Action</th></tr></thead>
                    <tbody>
                        $parentLink
                        ${rows.ifEmpty { """<tr><td colspan="3" style="color:#9ca3af;">Empty folder</td></tr>""" }}
                    </tbody>
                </table>
                <footer>PureFiles by QuietBit Studio — Offline &amp; Private</footer>
            </body>
            </html>
        """.trimIndent()
    }

    private fun decodeParam(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
