package com.example.tunnel

import android.content.Context
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicInteger
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

data class ActiveConnectionInfo(
    val id: String,
    val target: String,
    val protocol: String,
    var isVip: Boolean = false
)

object Telemetry {
    val bypassedCount = AtomicInteger(0)
    var adaptiveDelayMs = 500
    val activeConnections = ConcurrentHashMap<String, ActiveConnectionInfo>()
    
    fun clear() {
        bypassedCount.set(0)
        activeConnections.clear()
    }
}

class TunnelEngine(
    private val context: Context,
    private val configManager: ConfigManager
) {
    private val tag = "TunnelEngine"
    private var serverSocket: ServerSocket? = null
    private val threadPool = Executors.newCachedThreadPool()
    
    @Volatile
    var isRunning = false
        private set

    // Speed Tracking (bytes in last second)
    private val bytesDownloadedLastSecond = AtomicLong(0)
    private val bytesUploadedLastSecond = AtomicLong(0)
    
    val totalDownloaded = AtomicLong(0)
    val totalUploaded = AtomicLong(0)

    private var statsThread: Thread? = null
    private var statsListener: ((downSpeed: String, upSpeed: String, totalDown: Long, totalUp: Long) -> Unit)? = null

    // For round-robin balancing
    private val serverIndex = AtomicLong(0)

    // Global Session ID
    @Volatile
    private var sessionId = java.util.UUID.randomUUID().toString().replace("-", "").take(12)

    // Active sockets registry for global watchdog aborts
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()

    fun registerStatsListener(listener: (downSpeed: String, upSpeed: String, totalDown: Long, totalUp: Long) -> Unit) {
        this.statsListener = listener
    }

    fun startEngine() {
        if (isRunning) return
        isRunning = true
        totalDownloaded.set(0)
        totalUploaded.set(0)
        bytesDownloadedLastSecond.set(0)
        bytesUploadedLastSecond.set(0)
        
        // Generate initial Session ID
        sessionId = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        activeSockets.clear()

        val port = configManager.getProxyPort()
        val msgStart = "Starting proxy server on port $port..."
        Log.i(tag, msgStart)
        AppLogger.log(msgStart)

        try {
            // Bind to 0.0.0.0 for LAN sharing
            serverSocket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", port))
            }
        } catch (e: Exception) {
            val msgErr = "Failed to bind ServerSocket: ${e.message}"
            Log.e(tag, msgErr, e)
            AppLogger.log(msgErr)
            isRunning = false
            return
        }

        // Main client-acceptance loop
        threadPool.execute {
            while (isRunning) {
                try {
                    val clientSocket = serverSocket?.accept() ?: break
                    // We don't want to spam the log for every connection, but maybe we can
                    // Log.d(tag, "New connection accepted from: ${clientSocket.remoteSocketAddress}")
                    threadPool.execute {
                        handleClient(clientSocket)
                    }
                } catch (e: Exception) {
                    if (isRunning) {
                        Log.e(tag, "Error accepting connection: ${e.message}")
                    }
                }
            }
        }

        // Stats tracking loop
        statsThread = Thread {
            while (isRunning) {
                try {
                    Thread.sleep(1000)
                    val downBytes = bytesDownloadedLastSecond.getAndSet(0)
                    val upBytes = bytesUploadedLastSecond.getAndSet(0)

                    val downSpeedStr = formatSpeed(downBytes)
                    val upSpeedStr = formatSpeed(upBytes)

                    statsListener?.invoke(downSpeedStr, upSpeedStr, totalDownloaded.get(), totalUploaded.get())
                } catch (e: InterruptedException) {
                    break
                } catch (e: Exception) {
                    Log.e(tag, "Error in stats thread: ${e.message}")
                }
            }
        }.apply { start() }

        // Session Traffic Watchdog loop
        threadPool.execute {
            sessionTrafficWatchdogLoop()
        }
    }

    fun stopEngine() {
        if (!isRunning) return
        isRunning = false
        Log.i(tag, "Stopping proxy server...")
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            Log.e(tag, "Error closing ServerSocket: ${e.message}")
        }
        serverSocket = null
        
        statsThread?.interrupt()
        statsThread = null

        // Close all active sockets
        for (sock in activeSockets) {
            try { sock.close() } catch (e: Exception) {}
        }
        activeSockets.clear()

        threadPool.shutdownNow()
        Log.i(tag, "Proxy server stopped.")
    }

    /**
     * Parse client HTTP request and proxy through obfuscated tunnel
     */
    private fun handleClient(clientSocket: Socket) {
        activeSockets.add(clientSocket)
        
        threadPool.execute {
            try {
                val clientOutput = clientSocket.getOutputStream()
                val rawInput = clientSocket.getInputStream()
                val clientInput = java.io.PushbackInputStream(rawInput, 1)
                
                val firstByte = clientInput.read()
                if (firstByte == -1) {
                    clientSocket.close()
                    activeSockets.remove(clientSocket)
                    return@execute
                }
                
                if (firstByte == 0x05) {
                    Socks5Handler.handle(clientSocket, clientInput, clientOutput, this@TunnelEngine)
                    return@execute
                }
                
                clientInput.unread(firstByte)
                
                // Read proxy request headers
                val headers = readHeaders(clientInput) ?: return@execute
                if (headers.isEmpty()) {
                    clientSocket.close()
                    activeSockets.remove(clientSocket)
                    return@execute
                }
    
                val firstLine = headers[0]
                val parts = firstLine.split(" ")
                if (parts.size < 2) {
                    clientSocket.close()
                    activeSockets.remove(clientSocket)
                    return@execute
                }
    
                val method = parts[0]
                val urlString = parts[1]
    
                var targetHost = ""
                var targetPort = 80
                var reconstructedHeaders: ByteArray? = null
    
                if (method.equals("CONNECT", ignoreCase = true)) {
                    val targetInfo = TargetParser.parse(urlString, 443)
                    targetHost = targetInfo.host
                    targetPort = targetInfo.port
                    
                    val response = "HTTP/1.1 200 Connection Established\r\nProxy-Agent: AAKAVORTEX\r\n\r\n"
                    clientOutput.write(response.toByteArray(StandardCharsets.US_ASCII))
                    clientOutput.flush()
                } else {
                    var cleanUrl = urlString
                    if (cleanUrl.startsWith("http://", ignoreCase = true)) cleanUrl = cleanUrl.substring(7)
                    val slashIndex = cleanUrl.indexOf('/')
                    val hostPart = if (slashIndex != -1) cleanUrl.substring(0, slashIndex) else cleanUrl
                    
                    val targetInfo = TargetParser.parse(hostPart, 80)
                    targetHost = targetInfo.host
                    targetPort = targetInfo.port
                    
                    reconstructedHeaders = headers.joinToString("\r\n", postfix = "\r\n\r\n").toByteArray(StandardCharsets.UTF_8)
                }
    
                if (targetHost.isEmpty()) {
                    clientSocket.close()
                    activeSockets.remove(clientSocket)
                    return@execute
                }
    
                if (RoutingEngine.shouldBypass(targetHost)) {
                    val msg = "DIRECT Bypass: $targetHost:$targetPort"
                    Log.i(tag, msg)
                    AppLogger.log("🚀 $msg")
                    establishDirect(targetHost, targetPort, clientSocket, clientInput, clientOutput, reconstructedHeaders)
                } else {
                    val msg = "Tunneling: $targetHost:$targetPort"
                    Log.i(tag, msg)
                    AppLogger.log(msg)
                    establishTunnel(targetHost, targetPort, clientSocket, clientInput, clientOutput, method, reconstructedHeaders)
                }
    
            } catch (e: Exception) {
                Log.e(tag, "Error handling client: ${e.message}")
                try { clientSocket.close() } catch (ex: Exception) {}
                activeSockets.remove(clientSocket)
            }
        }
    }

    fun establishDirect(
        host: String,
        port: Int,
        clientSocket: Socket,
        clientInput: InputStream,
        clientOutput: OutputStream,
        reconstructedHeaders: ByteArray?
    ) {
        Telemetry.bypassedCount.incrementAndGet()
        val connId = java.util.UUID.randomUUID().toString()
        Telemetry.activeConnections[connId] = ActiveConnectionInfo(connId, "$host:$port", "TCP", isVip = false)
        
        threadPool.execute {
            var directSocket: Socket? = null
            try {
                directSocket = Socket(host, port)
                directSocket.soTimeout = 60000
                
                val serverInput = directSocket.getInputStream()
                val serverOutput = directSocket.getOutputStream()

                if (reconstructedHeaders != null && reconstructedHeaders.isNotEmpty()) {
                    serverOutput.write(reconstructedHeaders)
                    serverOutput.flush()
                }

                // Forward client -> server
                threadPool.execute {
                    try {
                        val buffer = ByteArray(16384)
                        var read: Int
                        while (clientInput.read(buffer).also { read = it } != -1) {
                            serverOutput.write(buffer, 0, read)
                            serverOutput.flush()
                        }
                    } catch (e: Exception) {
                        // ignore
                    } finally {
                        try { directSocket?.close() } catch (e: Exception) {}
                    }
                }

                // Forward server -> client
                val buffer = ByteArray(16384)
                var read: Int
                while (serverInput.read(buffer).also { read = it } != -1) {
                    clientOutput.write(buffer, 0, read)
                    clientOutput.flush()
                }

            } catch (e: Exception) {
                Log.e(tag, "Direct connection failed to $host:$port - ${e.message}")
            } finally {
                try { clientSocket.close() } catch (e: Exception) {}
                try { directSocket?.close() } catch (e: Exception) {}
                Telemetry.activeConnections.remove(connId)
            }
        }
    }
    private fun readHeaders(inputStream: InputStream): List<String>? {
        val lines = mutableListOf<String>()
        val builder = java.lang.StringBuilder()
        var lastChar = 0
        
        while (isRunning) {
            val byte = inputStream.read()
            if (byte == -1) break
            
            val char = byte.toChar()
            if (char == '\n' && lastChar == '\r'.code) {
                // Remove trailing '\r'
                if (builder.isNotEmpty()) {
                    builder.setLength(builder.length - 1)
                }
                val line = builder.toString()
                if (line.isEmpty()) {
                    return lines // End of headers
                }
                lines.add(line)
                builder.setLength(0)
            } else {
                builder.append(char)
            }
            lastChar = byte
        }
        return if (lines.isEmpty()) null else lines
    }

    /**
     * Encodes connection metadata: packed into JSON, Base64-encoded, and REVERSED.
     */
    fun encodeMetadata(
        action: String,
        sessionId: String,
        tunnelId: String,
        token: String,
        host: String = "",
        port: Int = 80,
        net: String = "tcp"
    ): String {
        val json = JSONObject().apply {
            put("a", action)
            put("s", sessionId)
            put("t", tunnelId)
            put("h", host)
            put("p", port)
            put("k", token)
            put("net", net)
        }
        val jsonStr = json.toString()
        val base64 = Base64.encodeToString(jsonStr.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return base64.reversed()
    }

    fun sendUdpOverHttp(
        host: String,
        port: Int,
        payload: ByteArray,
        clientIp: InetAddress,
        clientPort: Int,
        localUdpSocket: DatagramSocket
    ) {
        // Since UDP is connectionless, but our tunnel is connection-oriented,
        // we might need to map (clientIp:clientPort -> tunnelId).
        // For simplicity, we can just open a short-lived POST that returns the response, 
        // OR we can establish a UDP tunnel if one doesn't exist for this host:port.
        // Let's implement establishUdpTunnel instead.
        establishUdpTunnel(host, port, payload, clientIp, clientPort, localUdpSocket)
    }

    private fun establishUdpTunnel(
        host: String,
        port: Int,
        initialPayload: ByteArray,
        clientIp: InetAddress,
        clientPort: Int,
        localUdpSocket: DatagramSocket
    ) {
        val servers = configManager.getServers()
        if (servers.isEmpty()) return
        val server = servers[(serverIndex.getAndIncrement() % servers.size).toInt()]
        val tunnelId = java.util.UUID.randomUUID().toString()

        // 1. Reader Thread
        threadPool.execute {
            var connection: HttpURLConnection? = null
            try {
                val obfuscatedMeta = encodeMetadata("t", sessionId, tunnelId, server.token, host, port, "udp")
                val targetUrl = URL("${server.url}?_v=$obfuscatedMeta")
                connection = targetUrl.openConnection() as HttpURLConnection
                connection.apply {
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    setRequestProperty("Authorization", "Bearer ${server.token}")
                    setRequestProperty("X-System-Token", server.token)
                    connectTimeout = 10000
                    readTimeout = 60000 // UDP tunnel might idle
                }

                if (connection.responseCode == 200) {
                    val reader = connection.inputStream.bufferedReader(StandardCharsets.UTF_8)
                    while (isRunning && !localUdpSocket.isClosed) {
                        val line = reader.readLine() ?: break
                        if (line.trim().isEmpty()) continue
                        try {
                            val rawBytes = android.util.Base64.decode(line.reversed(), android.util.Base64.NO_WRAP)
                            val packet = DatagramPacket(rawBytes, rawBytes.size, clientIp, clientPort)
                            localUdpSocket.send(packet)
                        } catch (e: Exception) {
                            Log.e(tag, "UDP Reader error: ${e.message}")
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "UDP tunnel reader failed: ${e.message}")
            } finally {
                connection?.disconnect()
            }
        }

        // 2. Write initial payload
        threadPool.execute {
            postWriteData(server.url, server.token, tunnelId, initialPayload, "udp")
        }
    }
    private fun postWriteData(srvUrl: String, srvToken: String, tunnelId: String, data: ByteArray, net: String = "tcp") {
        val obfuscatedMeta = encodeMetadata("w", sessionId, tunnelId, srvToken, net = net)
        val url = URL("$srvUrl?_v=$obfuscatedMeta")
        var conn: HttpURLConnection? = null
        try {
            conn = url.openConnection() as HttpURLConnection
            conn.apply {
                doOutput = true
                requestMethod = "POST"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                setRequestProperty("Authorization", "Bearer $srvToken")
                setRequestProperty("X-System-Token", srvToken)
                connectTimeout = 8000
                readTimeout = 8000
            }

            // Obfuscate payload: Base64 and reverse!
            val base64Str = Base64.encodeToString(data, Base64.NO_WRAP)
            val reversedPayload = base64Str.reversed()

            conn.outputStream.use { os ->
                os.write(reversedPayload.toByteArray(StandardCharsets.UTF_8))
                os.flush()
            }

            val responseCode = conn.responseCode
            if (responseCode != 200) {
                Log.e(tag, "Write chunk failed with response code $responseCode")
            }
        } catch (e: Exception) {
            Log.e(tag, "Error in postWriteData: ${e.message}")
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Tunnel the traffic using the configured obfuscated protocol and server pools
     */
    fun establishTunnel(
        host: String,
        port: Int,
        clientSocket: Socket,
        clientInput: InputStream,
        clientOutput: OutputStream,
        method: String,
        reconstructedHeaders: ByteArray?,
        net: String = "tcp"
    ) {
        val servers = configManager.getServers()
        if (servers.isEmpty()) {
            Log.e(tag, "No servers configured!")
            try { clientSocket.close() } catch (e: Exception) {}
            return
        }

        // Round-Robin server selection
        val idx = (serverIndex.getAndIncrement() % servers.size).toInt()
        val server = servers[idx]
        
        val adv = configManager.getAdvancedSettings()
        val tunnelId = java.util.UUID.randomUUID().toString()
        val tunnelUptimeStart = System.currentTimeMillis()
        val totalBytesTransferredInTunnel = AtomicLong(0)
        val lastActiveTime = AtomicLong(System.currentTimeMillis())

        val connInfo = ActiveConnectionInfo(tunnelId, "$host:$port", net.uppercase(), isVip = false)
        Telemetry.activeConnections[tunnelId] = connInfo

        // 1. Start Reader Thread (GET action="t")
        threadPool.execute {
            var connection: HttpURLConnection? = null
            try {
                val obfuscatedMeta = encodeMetadata("t", sessionId, tunnelId, server.token, host, port, net)
                val targetUrl = URL("${server.url}?_v=$obfuscatedMeta")
                
                connection = targetUrl.openConnection() as HttpURLConnection
                connection.apply {
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    setRequestProperty("Authorization", "Bearer ${server.token}")
                    setRequestProperty("X-System-Token", server.token)
                    setRequestProperty("Connection", "keep-alive")
                    connectTimeout = 10000
                    readTimeout = 0 // Stream/infinite timeout
                }

                val responseCode = connection.responseCode
                if (responseCode == 200) {
                    val reader = connection.inputStream.bufferedReader(StandardCharsets.UTF_8)
                    while (isRunning) {
                        val line = reader.readLine() ?: break
                        if (line.trim().isEmpty()) continue
                        
                        try {
                            val reversedB64 = line.reversed()
                            val rawBytes = Base64.decode(reversedB64, Base64.NO_WRAP)
                            
                            // Check for Hub Rejections
                            if (rawBytes.size >= 11 && String(rawBytes, 0, 11) == "ERR_ST_CONN") {
                                Log.e(tag, "Hub Reject: ${String(rawBytes)}")
                                break
                            }
                            
                            clientOutput.write(rawBytes)
                            clientOutput.flush()
                            
                            bytesDownloadedLastSecond.addAndGet(rawBytes.size.toLong())
                            totalDownloaded.addAndGet(rawBytes.size.toLong())
                            totalBytesTransferredInTunnel.addAndGet(rawBytes.size.toLong())
                            lastActiveTime.set(System.currentTimeMillis())
                        } catch (e: Exception) {
                            Log.e(tag, "Error parsing streamed line: ${e.message}")
                            break
                        }
                    }
                } else {
                    Log.e(tag, "Reader thread got non-200 HTTP code: $responseCode")
                }
            } catch (e: Exception) {
                Log.e(tag, "Exception in reader thread: ${e.message}")
            } finally {
                connection?.disconnect()
                try { clientSocket.close() } catch (e: Exception) {}
            }
        }

        // 2. Main Writer Loop (POST action="w")
        try {
            // Send reconstructed headers if present (for HTTP GET/POST proxying)
            if (reconstructedHeaders != null && reconstructedHeaders.isNotEmpty()) {
                postWriteData(server.url, server.token, tunnelId, reconstructedHeaders, net)
                bytesUploadedLastSecond.addAndGet(reconstructedHeaders.size.toLong())
                totalUploaded.addAndGet(reconstructedHeaders.size.toLong())
                totalBytesTransferredInTunnel.addAndGet(reconstructedHeaders.size.toLong())
                lastActiveTime.set(System.currentTimeMillis())
            }

            val buffer = ByteArray(16384)
            clientSocket.soTimeout = 60000
            
            while (isRunning) {
                // Watchdog Check
                val now = System.currentTimeMillis()
                val idleSeconds = (now - lastActiveTime.get()) / 1000
                val elapsedSeconds = (now - tunnelUptimeStart) / 1000
                
                if (idleSeconds > adv.idleTimeout) {
                    Log.w(tag, "Watchdog: Tunnel idle limit reached ($idleSeconds s)")
                    break
                }
                
                if (elapsedSeconds > adv.maxTunnelUptime) {
                    val totalKbps = (totalBytesTransferredInTunnel.get() / 1024.0) / elapsedSeconds
                    if (totalKbps < adv.activeTransferThresholdKbps) {
                        Log.w(tag, "Watchdog: Tunnel uptime limit reached ($elapsedSeconds s)")
                        break
                    } else {
                        // Immune! VIP watchdogs!
                        connInfo.isVip = true
                        Log.d(tag, "VIP Watchdog: Tunnel immune. Speed: ${"%.2f".format(totalKbps)} KB/s")
                    }
                }

                // Read from client and post
                val read = clientInput.read(buffer)
                if (read == -1) break
                
                if (read > 0) {
                    val payload = buffer.copyOfRange(0, read)
                    postWriteData(server.url, server.token, tunnelId, payload, net)
                    
                    bytesUploadedLastSecond.addAndGet(read.toLong())
                    totalUploaded.addAndGet(read.toLong())
                    totalBytesTransferredInTunnel.addAndGet(read.toLong())
                    lastActiveTime.set(System.currentTimeMillis())
                }
            }
        } catch (e: Exception) {
            Log.e(tag, "Exception in writer thread: ${e.message}")
        } finally {
            Telemetry.activeConnections.remove(tunnelId)
            try { clientSocket.close() } catch (e: Exception) {}
        }
    }

    /**
     * Session traffic watchdog to clear inactive pools and renew session ID
     */
    private fun sessionTrafficWatchdogLoop() {
        var lastCheckedTraffic = 0L
        val adv = configManager.getAdvancedSettings()
        val lowTrafficThresholdBytes = adv.lowTrafficThresholdMb * 1024 * 1024
        
        while (isRunning) {
            try {
                Thread.sleep(adv.lowTrafficTimeout * 1000L)
                val currentTotalTraffic = totalDownloaded.get() + totalUploaded.get()
                val trafficDiff = currentTotalTraffic - lastCheckedTraffic
                
                if (trafficDiff < lowTrafficThresholdBytes) {
                    val oldSession = sessionId
                    sessionId = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
                    Log.i(tag, "[GLOBAL WATCHDOG] Traffic low. Renewed Session ID to: $sessionId")
                    
                    // Notify servers to clear old session in a background thread
                    threadPool.execute {
                        notifyServerSessionClear(oldSession)
                    }

                    // Abort existing connections
                    for (sock in activeSockets) {
                        try { sock.close() } catch (ex: Exception) {}
                    }
                    activeSockets.clear()
                }
                lastCheckedTraffic = currentTotalTraffic
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                Log.e(tag, "Error in session traffic watchdog: ${e.message}")
            }
        }
    }

    /**
     * Notifies old session clear on the nodes
     */
    private fun notifyServerSessionClear(oldSessionId: String) {
        val servers = configManager.getServers()
        for (srv in servers) {
            try {
                val obfuscatedMeta = encodeMetadata("c", oldSessionId, "", srv.token)
                val url = URL("${srv.url}?_v=$obfuscatedMeta")
                val conn = url.openConnection() as HttpURLConnection
                conn.apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val responseCode = conn.responseCode
                Log.d(tag, "Cleared old session on ${srv.url}, response: $responseCode")
                conn.disconnect()
            } catch (e: Exception) {
                Log.e(tag, "Failed to clear session on ${srv.url}: ${e.message}")
            }
        }
    }

    private fun formatSpeed(bytes: Long): String {
        val kb = bytes / 1024.0
        return if (kb > 1024) {
            val mb = kb / 1024.0
            "%.1f MB/s".format(mb)
        } else {
            "%.1f KB/s".format(kb)
        }
    }
}
