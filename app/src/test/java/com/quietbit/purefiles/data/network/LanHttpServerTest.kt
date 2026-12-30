package com.quietbit.purefiles.data.network

import com.google.common.truth.Truth.assertThat
import fi.iki.elonen.NanoHTTPD
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.ServerSocket

class LanHttpServerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var server: PureFilesHttpServer? = null
    private var port: Int = 0
    private val client = OkHttpClient.Builder().followRedirects(false).build()

    @Before
    fun setUp() {
        port = ServerSocket(0).use { it.localPort }
    }

    @After
    fun tearDown() {
        server?.stop()
    }

    @Test
    fun `PIN-protected LAN HTTP Drop blocks unauthorized download and serves file with PIN`() {
        val sharedRoot = tempFolder.newFolder("wifi_drop")
        File(sharedRoot, "hello.txt").writeText("PureFiles Local LAN Transfer")

        val events = mutableListOf<String>()
        server = PureFilesHttpServer(
            port = port,
            rootDir = sharedRoot,
            pinCode = "2468",
            onTransferEvent = { events.add(it) }
        ).apply {
            start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        }

        // 1. Without PIN, returns PIN entry HTML instead of file content
        client.newCall(
            Request.Builder().url("http://127.0.0.1:$port/download?path=hello.txt").build()
        ).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            assertThat(body).contains("Enter the PIN")
            assertThat(body).doesNotContain("PureFiles Local LAN Transfer")
        }

        // 2. With valid PIN, downloads the exact file content
        client.newCall(
            Request.Builder().url("http://127.0.0.1:$port/download?path=hello.txt&pin=2468").build()
        ).execute().use { resp ->
            assertThat(resp.code).isEqualTo(200)
            assertThat(resp.body?.string()).isEqualTo("PureFiles Local LAN Transfer")
        }
        assertThat(events).contains("↓ hello.txt")

        // 3. Directory traversal outside shared root is strictly forbidden (HTTP 403)
        client.newCall(
            Request.Builder().url("http://127.0.0.1:$port/download?path=../../outside.txt&pin=2468").build()
        ).execute().use { resp ->
            assertThat(resp.code).isEqualTo(403)
        }
    }
}
