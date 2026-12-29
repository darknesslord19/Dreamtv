// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.transfer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

data class TransferredExtensionPayload(
    val repoUrls: List<String>,
    val ecosystem: String,
    val sentFromDevice: String,
    val receivedAtMs: Long = System.currentTimeMillis()
)

class QrExtensionTransferServer(
    private val port: Int = 45921
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val sessionPin: String = (100000 + SecureRandom().nextInt(899999)).toString()

    private val _receivedPayloads = MutableStateFlow<List<TransferredExtensionPayload>>(emptyList())
    val receivedPayloads: StateFlow<List<TransferredExtensionPayload>> = _receivedPayloads.asStateFlow()

    val pairingUrl: String
        get() = "http://${resolveLanIp()}:$port/send?pin=$sessionPin"

    fun start(onPayloadReceived: (TransferredExtensionPayload) -> Unit) {
        if (!running.compareAndSet(false, true)) return
        scope.launch {
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                while (running.get()) {
                    val client = ss.accept()
                    launch { handleClient(client, onPayloadReceived) }
                }
            }
        }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handleClient(
        socket: Socket,
        onPayloadReceived: (TransferredExtensionPayload) -> Unit
    ) {
        socket.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val out = sock.getOutputStream()
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1]

            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                }
            }

            if (method == "GET" && path.startsWith("/send")) {
                writeHtml(out, 200, buildMobileUploadPage())
                return
            }

            if (method == "POST" && path.startsWith("/api/push")) {
                val bodyChars = CharArray(contentLength.coerceIn(0, 128_000))
                if (contentLength > 0) reader.read(bodyChars)
                val body = String(bodyChars)
                val parsed = runCatching { parsePayload(body) }.getOrNull()
                if (parsed == null || parsed.first != sessionPin) {
                    writeJson(out, 403, """{"ok":false,"error":"Invalid PIN"}""")
                    return
                }
                val payload = parsed.second
                _receivedPayloads.update { listOf(payload) + it }
                onPayloadReceived(payload)
                writeJson(out, 200, """{"ok":true,"count":${payload.repoUrls.size}}""")
                return
            }

            writeJson(out, 404, """{"ok":false,"error":"Not found"}""")
        }
    }

    private fun parsePayload(raw: String): Pair<String, TransferredExtensionPayload> {
        val obj = JSONObject(raw)
        val pin = obj.optString("pin")
        val eco = obj.optString("ecosystem", "AUTO")
        val sender = obj.optString("device", "Phone")
        val arr: JSONArray = obj.optJSONArray("urls") ?: JSONArray()
        val urls = (0 until arr.length())
            .map { arr.optString(it).trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
        return pin to TransferredExtensionPayload(urls, eco, sender)
    }

    private fun resolveLanIp(): String = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")

    private fun writeHtml(out: OutputStream, status: Int, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        out.write("HTTP/1.1 $status OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(bytes)
        out.flush()
    }

    private fun writeJson(out: OutputStream, status: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        out.write("HTTP/1.1 $status OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(bytes)
        out.flush()
    }

    private fun buildMobileUploadPage(): String = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Send Extensions to KizaKu TV</title>
        <style>body{background:#3E444D;color:#F3F5F8;font-family:sans-serif;padding:24px;max-width:460px;margin:auto}
        textarea,select,button{width:100%;padding:12px;margin:8px 0;border-radius:10px;border:1px solid #6E7785;background:#2F343B;color:#fff;box-sizing:border-box}
        button{background:#8A94A3;color:#1C2026;font-weight:bold;cursor:pointer}</style></head>
        <body><h2>Send to KizaKu TV</h2><p>Paste repository or plugin URLs (one per line):</p>
        <textarea id="urls" rows="5" placeholder="https://raw.githubusercontent.com/HnDK0/external-sources/refs/heads/v2/index.yaml"></textarea>
        <select id="eco"><option>AUTO</option><option>MiruTime</option><option>CloudStream</option><option>Aniyomi</option><option>Mihon</option><option>LNReader</option><option>NovelSourcery</option></select>
        <button onclick="send()">Send to TV</button><p id="msg"></p>
        <script>async function send(){const urls=document.getElementById('urls').value.split('\n').map(s=>s.trim()).filter(Boolean);
        const r=await fetch('/api/push',{method:'POST',headers:{'Content-Type':'application/json'},
        body:JSON.stringify({pin:'$sessionPin',ecosystem:document.getElementById('eco').value,device:navigator.userAgent.slice(0,32),urls})});
        const j=await r.json();document.getElementById('msg').innerText=j.ok?('Sent '+j.count+' repo(s) to TV!'):j.error;}</script></body></html>
    """.trimIndent()
}
