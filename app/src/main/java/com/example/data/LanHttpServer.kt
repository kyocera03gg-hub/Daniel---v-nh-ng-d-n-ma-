package com.example.data

import android.util.Log
import com.example.data.model.LedgerSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

class LanHttpServer(
    private val repo: LedgerRepository,
    private val scope: CoroutineScope,
    private val onSyncActivity: (String) -> Unit,
) {
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    @Volatile
    private var pinCode: String = ""
    @Volatile
    var boundPort: Int = 0
        private set

    val isRunning: Boolean
        get() = serverSocket != null && acceptJob?.isActive == true

    fun start(pin: String = "", preferredPort: Int = 8765): Result<Int> = runCatching {
        stop()
        pinCode = pin.trim()
        var sock: ServerSocket? = null
        for (p in preferredPort..(preferredPort + 5)) {
            try {
                sock = ServerSocket(p)
                boundPort = p
                break
            } catch (_: Exception) {
            }
        }
        val activeSocket = sock ?: error("Không mở được cổng LAN ($preferredPort..${preferredPort + 5})")
        serverSocket = activeSocket
        acceptJob = scope.launch(Dispatchers.IO) {
            while (isActive && !activeSocket.isClosed) {
                try {
                    val client = activeSocket.accept()
                    launch(Dispatchers.IO) { handleClient(client) }
                } catch (_: Exception) {
                    if (activeSocket.isClosed) break
                }
            }
        }
        boundPort
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        boundPort = 0
    }

    fun updatePin(pin: String) {
        pinCode = pin.trim()
    }

    fun getLocalUrls(): List<String> {
        val port = if (boundPort > 0) boundPort else 8765
        val out = mutableListOf<String>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        out.add("http://$ip:$port/sync")
                    }
                }
            }
        } catch (_: Exception) {
        }
        return out.distinct()
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 10_000
            val input = BufferedInputStream(s.getInputStream())
            val output = s.getOutputStream()

            val headerBytes = ByteArrayOutputStream()
            var cur: Int
            var matchCount = 0
            while (true) {
                cur = input.read()
                if (cur == -1) return
                headerBytes.write(cur)
                if ((matchCount == 0 && cur == '\r'.code) ||
                    (matchCount == 1 && cur == '\n'.code) ||
                    (matchCount == 2 && cur == '\r'.code) ||
                    (matchCount == 3 && cur == '\n'.code)
                ) {
                    matchCount++
                    if (matchCount == 4) break
                } else {
                    matchCount = if (cur == '\r'.code) 1 else 0
                }
                if (headerBytes.size() > 32 * 1024) return
            }

            val headerText = headerBytes.toString(Charsets.UTF_8.name())
            val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
            if (lines.isEmpty()) return
            val requestLine = lines.first().split(" ")
            val method = requestLine.getOrNull(0)?.uppercase() ?: "GET"

            val headers = mutableMapOf<String, String>()
            lines.drop(1).forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
            }

            if (method == "OPTIONS") {
                writeResponse(output, 204, "No Content", "application/json", "")
                return
            }

            val reqPin = headers["x-sync-pin"] ?: ""
            if (pinCode.isNotEmpty() && reqPin != pinCode) {
                writeResponse(output, 403, "Forbidden", "application/json; charset=utf-8", """{"error":"Sai ma PIN"}""")
                return
            }

            if (method == "GET") {
                val snap: LedgerSnapshot = repo.getCurrentSnapshot()
                val payload = JSONObject().apply {
                    put("device", "Android-STC")
                    put("state", SyncInterchangeManager.snapshotToWebJson(snap))
                }.toString()
                writeResponse(output, 200, "OK", "application/json; charset=utf-8", payload)
                onSyncActivity("Web PC đã tải dữ liệu (${snap.transactions.size} GD)")
                return
            }

            if (method == "POST") {
                val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
                if (contentLen <= 0 || contentLen > 20 * 1024 * 1024) {
                    writeResponse(output, 400, "Bad Request", "application/json", """{"error":"Empty or too large"}""")
                    return
                }
                val body = ByteArray(contentLen)
                var read = 0
                while (read < contentLen) {
                    val n = input.read(body, read, contentLen - read)
                    if (n <= 0) break
                    read += n
                }
                val bodyStr = String(body, 0, read, Charsets.UTF_8)
                val parsed = JSONObject(bodyStr)
                val remoteSnap = SyncInterchangeManager.webJsonToSnapshot(parsed, "local")
                val curSnap = repo.getCurrentSnapshot()
                val added = repo.importMergedSnapshot(curSnap, remoteSnap).getOrDefault(0)
                writeResponse(output, 200, "OK", "application/json", """{"ok":true}""")
                onSyncActivity("Web PC đã đồng bộ (+$added GD mới)")
                return
            }

            writeResponse(output, 405, "Method Not Allowed", "application/json", """{"error":"Method not allowed"}""")
        }
    }

    private fun writeResponse(
        out: java.io.OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: String,
    ) {
        try {
            val bodyBytes = body.toByteArray(Charsets.UTF_8)
            val head = buildString {
                append("HTTP/1.1 $code $reason\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
                append("Access-Control-Allow-Headers: Content-Type, X-Sync-Pin\r\n")
                append("Content-Type: $contentType\r\n")
                append("Content-Length: ${bodyBytes.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(head.toByteArray(Charsets.UTF_8))
            if (bodyBytes.isNotEmpty()) out.write(bodyBytes)
            out.flush()
        } catch (e: Exception) {
            Log.w("LanHttpServer", "Write error: ${e.message}")
        }
    }
}
