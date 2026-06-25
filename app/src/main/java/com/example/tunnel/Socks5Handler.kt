package com.example.tunnel

import android.util.Log
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.nio.ByteBuffer

object Socks5Handler {
    private const val TAG = "Socks5Handler"

    fun handle(
        clientSocket: Socket,
        clientInput: InputStream,
        clientOutput: OutputStream,
        tunnelEngine: TunnelEngine
    ) {
        try {
            // Read NMETHODS
            val nMethods = clientInput.read()
            if (nMethods <= 0) return
            val methods = ByteArray(nMethods)
            clientInput.read(methods)

            // Reply NO AUTH
            clientOutput.write(byteArrayOf(0x05, 0x00))
            clientOutput.flush()

            // Read Request
            val req = ByteArray(4)
            if (clientInput.read(req) < 4) return
            val ver = req[0]
            val cmd = req[1]
            val rsv = req[2]
            val atyp = req[3]

            var targetHost = ""
            val rawIpBytes = mutableListOf<Byte>()

            when (atyp.toInt()) {
                0x01 -> { // IPv4
                    val ip = ByteArray(4)
                    clientInput.read(ip)
                    rawIpBytes.addAll(ip.toList())
                    targetHost = InetAddress.getByAddress(ip).hostAddress ?: ""
                }
                0x03 -> { // Domain
                    val len = clientInput.read()
                    val domain = ByteArray(len)
                    clientInput.read(domain)
                    targetHost = String(domain)
                }
                0x04 -> { // IPv6
                    val ip = ByteArray(16)
                    clientInput.read(ip)
                    rawIpBytes.addAll(ip.toList())
                    targetHost = InetAddress.getByAddress(ip).hostAddress ?: ""
                }
                else -> return
            }

            val portBytes = ByteArray(2)
            clientInput.read(portBytes)
            val targetPort = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)

            if (cmd.toInt() == 0x01) { // CONNECT
                // Reply Success
                val rep = ByteArray(10)
                rep[0] = 0x05
                rep[1] = 0x00 // Success
                rep[2] = 0x00 // RSV
                rep[3] = 0x01 // IPv4
                // addr and port 0
                clientOutput.write(rep)
                clientOutput.flush()

                if (RoutingEngine.shouldBypass(targetHost)) {
                    AppLogger.log("🚀 DIRECT Bypass (SOCKS5): $targetHost:$targetPort")
                    tunnelEngine.establishDirect(targetHost, targetPort, clientSocket, clientInput, clientOutput, null)
                } else {
                    AppLogger.log("Tunneling (SOCKS5): $targetHost:$targetPort")
                    tunnelEngine.establishTunnel(targetHost, targetPort, clientSocket, clientInput, clientOutput, "CONNECT", null, "tcp")
                }

            } else if (cmd.toInt() == 0x03) { // UDP ASSOCIATE
                val udpSocket = DatagramSocket(0) // Bind to random port
                val localPort = udpSocket.localPort
                val localIpBytes = InetAddress.getByName("127.0.0.1").address

                val rep = ByteBuffer.allocate(10)
                rep.put(0x05)
                rep.put(0x00) // Success
                rep.put(0x00) // RSV
                rep.put(0x01) // IPv4
                rep.put(localIpBytes)
                rep.putShort(localPort.toShort())

                clientOutput.write(rep.array())
                clientOutput.flush()

                AppLogger.log("SOCKS5 UDP Associate established on port $localPort")

                // Start UDP listener thread
                Thread {
                    try {
                        val buffer = ByteArray(65535)
                        while (!udpSocket.isClosed && tunnelEngine.isRunning) {
                            val packet = DatagramPacket(buffer, buffer.size)
                            udpSocket.receive(packet)
                            // Extract SOCKS5 UDP Header
                            // +----+------+------+----------+----------+----------+
                            // |RSV | FRAG | ATYP | DST.ADDR | DST.PORT |   DATA   |
                            // +----+------+------+----------+----------+----------+
                            // | 2  |  1   |  1   | Variable |    2     | Variable |
                            // +----+------+------+----------+----------+----------+
                            val data = packet.data
                            val frag = data[2]
                            if (frag.toInt() != 0) continue // Fragmented packets not supported

                            var headerLen = 4
                            var udpHost = ""
                            when (data[3].toInt()) {
                                0x01 -> {
                                    val ip = data.copyOfRange(4, 8)
                                    udpHost = InetAddress.getByAddress(ip).hostAddress ?: ""
                                    headerLen += 4
                                }
                                0x03 -> {
                                    val len = data[4].toInt() and 0xFF
                                    udpHost = String(data, 5, len)
                                    headerLen += 1 + len
                                }
                                0x04 -> {
                                    val ip = data.copyOfRange(4, 20)
                                    udpHost = InetAddress.getByAddress(ip).hostAddress ?: ""
                                    headerLen += 16
                                }
                            }
                            val udpPort = ((data[headerLen].toInt() and 0xFF) shl 8) or (data[headerLen + 1].toInt() and 0xFF)
                            headerLen += 2

                            val payload = data.copyOfRange(headerLen, packet.length)
                            
                            if (RoutingEngine.shouldBypass(udpHost)) {
                                // direct UDP
                                val dSocket = DatagramSocket()
                                val outPacket = DatagramPacket(payload, payload.size, InetAddress.getByName(udpHost), udpPort)
                                dSocket.send(outPacket)
                                dSocket.close()
                            } else {
                                // send via tunnel
                                tunnelEngine.sendUdpOverHttp(udpHost, udpPort, payload, packet.address, packet.port, udpSocket)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "SOCKS5 UDP failed: ${e.message}")
                    }
                }.start()

                // Keep TCP connection alive, if client drops it, we close UDP socket
                try {
                    while (clientInput.read() != -1) { }
                } catch (e: Exception) {}
                udpSocket.close()
                clientSocket.close()
            } else {
                // Command not supported
                val rep = byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0)
                clientOutput.write(rep)
                clientSocket.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in SOCKS5 handler: ${e.message}")
            try { clientSocket.close() } catch (ex: Exception) {}
        }
    }
}
