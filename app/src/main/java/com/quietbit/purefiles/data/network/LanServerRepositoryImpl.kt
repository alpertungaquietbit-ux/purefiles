package com.quietbit.purefiles.data.network

import android.content.Context
import android.net.wifi.WifiManager
import com.quietbit.purefiles.data.service.FileOperationService
import com.quietbit.purefiles.domain.model.LanServerState
import com.quietbit.purefiles.domain.repository.LanServerRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LanServerRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : LanServerRepository {

    private val mutex = Mutex()
    private var activeServer: PureFilesHttpServer? = null

    private val _serverState = MutableStateFlow(LanServerState())
    override val serverState: StateFlow<LanServerState> = _serverState.asStateFlow()

    override suspend fun startServer(
        rootDirPath: String,
        port: Int,
        pinCode: String?
    ): Result<LanServerState> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                stopInternal()
                val rootDir = File(rootDirPath)
                if (!rootDir.exists()) {
                    rootDir.mkdirs()
                }
                require(rootDir.exists() && rootDir.isDirectory) {
                    "Shared folder is not accessible: $rootDirPath"
                }

                val cleanPin = pinCode?.trim()?.takeIf { it.isNotEmpty() }
                val ip = resolveLocalLanIp()
                var chosenPort = port
                var startedServer: PureFilesHttpServer? = null

                // Try requested port first, then fallback ports if occupied
                for (attempt in 0..4) {
                    val candidatePort = port + attempt
                    val candidate = PureFilesHttpServer(
                        port = candidatePort,
                        rootDir = rootDir,
                        pinCode = cleanPin,
                        onTransferEvent = { event ->
                            _serverState.update { current ->
                                current.copy(
                                    recentTransfers = (listOf(event) + current.recentTransfers).take(15)
                                )
                            }
                        }
                    )
                    val ok = runCatching {
                        candidate.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                        true
                    }.getOrDefault(false)
                    if (ok) {
                        chosenPort = candidatePort
                        startedServer = candidate
                        break
                    }
                }

                val server = startedServer ?: error("Unable to bind local Wi-Fi port ($port..${port + 4})")
                activeServer = server

                val url = "http://$ip:$chosenPort"
                val newState = LanServerState(
                    isRunning = true,
                    ipAddress = ip,
                    port = chosenPort,
                    url = url,
                    pinCode = cleanPin,
                    sharedRootPath = rootDir.absolutePath,
                    recentTransfers = emptyList()
                )
                _serverState.value = newState
                runCatching { FileOperationService.startLanNotification(context, url) }
                newState
            }
        }
    }

    override suspend fun stopServer() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                stopInternal()
            }
        }
    }

    private fun stopInternal() {
        runCatching { activeServer?.stop() }
        activeServer = null
        _serverState.value = LanServerState(isRunning = false)
        runCatching { FileOperationService.stopService(context) }
    }

    private fun resolveLocalLanIp(): String {
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress ?: continue
                    }
                }
            }
        }
        runCatching {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val ipInt = wifiManager?.connectionInfo?.ipAddress ?: 0
            if (ipInt != 0) {
                return String.format(
                    Locale.US,
                    "%d.%d.%d.%d",
                    ipInt and 0xff,
                    ipInt shr 8 and 0xff,
                    ipInt shr 16 and 0xff,
                    ipInt shr 24 and 0xff
                )
            }
        }
        return "127.0.0.1"
    }
}
