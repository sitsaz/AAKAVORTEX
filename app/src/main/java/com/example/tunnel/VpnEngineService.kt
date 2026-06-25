package com.example.tunnel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VpnEngineService : VpnService() {
    private val tag = "VpnEngineService"
    private var vpnInterface: ParcelFileDescriptor? = null
    private var tunnelEngine: TunnelEngine? = null
    private val binder = LocalBinder()

    companion object {
        const val ACTION_START = "com.example.tunnel.START"
        const val ACTION_STOP = "com.example.tunnel.STOP"
        const val CHANNEL_ID = "AAKAVORTEXChannel"
        const val NOTIFICATION_ID = 2026
        
        @Volatile
        var isServiceRunning = false
            private set

        @Volatile
        var downloadSpeed = "0.0 KB/s"
            private set

        @Volatile
        var uploadSpeed = "0.0 KB/s"
            private set
            
        @Volatile
        var totalDown = 0L
            private set
            
        @Volatile
        var totalUp = 0L
            private set

        // Global stats callbacks
        private var stateListener: ((Boolean) -> Unit)? = null
        private var statsListener: ((String, String, Long, Long) -> Unit)? = null

        fun registerStateListener(listener: (Boolean) -> Unit) {
            this.stateListener = listener
            listener(isServiceRunning)
        }

        fun registerStatsListener(listener: (String, String, Long, Long) -> Unit) {
            this.statsListener = listener
            listener(downloadSpeed, uploadSpeed, totalDown, totalUp)
        }
    }

    inner class LocalBinder : Binder() {
        fun getService(): VpnEngineService = this@VpnEngineService
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action == SERVICE_INTERFACE) {
            return super.onBind(intent)
        }
        return binder
    }

    override fun onCreate() {
        super.onCreate()
        val configManager = ConfigManager(this)
        tunnelEngine = TunnelEngine(this, configManager)
        tunnelEngine?.registerStatsListener { down, up, totDown, totUp ->
            downloadSpeed = down
            uploadSpeed = up
            totalDown = totDown
            totalUp = totUp
            statsListener?.invoke(down, up, totDown, totUp)
        }
        
        CoroutineScope(Dispatchers.IO).launch {
            if (!RoutingEngine.isReady) {
                AppLogger.log("Initializing Smart Routing Engine...")
                RoutingEngine.initialize(this@VpnEngineService)
                AppLogger.log("Routing Engine ready (Bypass DB Loaded)")
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_START) {
            startTunnel()
        } else if (action == ACTION_STOP) {
            stopTunnel()
        }
        return START_STICKY
    }

    private fun startTunnel() {
        if (isServiceRunning) return
        isServiceRunning = true
        stateListener?.invoke(true)
        AppLogger.clear()
        AppLogger.log("Starting Tunnel Service...")

        createNotificationChannel()
        val notification = createNotification("Service Connected", "AAKAVORTEX Proxy Server active.")
        startForeground(NOTIFICATION_ID, notification)

        val configManager = ConfigManager(this)
        val isVpn = configManager.isVpnMode()

        // Start local proxy engine
        tunnelEngine?.startEngine()

        if (isVpn) {
            establishVpnInterface()
        }

        Log.i(tag, "Tunnel service successfully started (VPN Mode: $isVpn).")
    }

    private fun establishVpnInterface() {
        try {
            val builder = Builder()
            builder.setSession("AAKAVORTEXSession")
            builder.setMtu(1500)
            
            // Add custom local route & private IP
            builder.addAddress("10.0.0.2", 24)
            
            // Route only a specific private IP to the VPN to show the VPN icon.
            // DO NOT route 0.0.0.0/0, otherwise DNS and non-HTTP traffic will blackhole
            // because we do not have a tun2socks implementation to process raw IP packets.
            // Android's setHttpProxy will still intercept HTTP/HTTPS traffic!
            builder.addRoute("10.0.0.0", 24)
            
            // Bypass our own app to prevent routing loops for the proxy's outbound traffic
            builder.addDisallowedApplication(packageName)
            
            // Exclude loopback/local gateway connections to avoid loop crashes
            builder.addDnsServer("8.8.8.8")
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
                val proxyPort = ConfigManager(this).getProxyPort()
                builder.setHttpProxy(android.net.ProxyInfo.buildDirectProxy("127.0.0.1", proxyPort))
            }

            vpnInterface = builder.establish()
            val msg = "VPN TUN Interface successfully established."
            Log.i(tag, msg)
            AppLogger.log(msg)
        } catch (e: Exception) {
            val err = "Failed to establish VPN TUN Interface: ${e.message}"
            Log.e(tag, err, e)
            AppLogger.log(err)
        }
    }

    private fun stopTunnel() {
        if (!isServiceRunning) return
        isServiceRunning = false
        stateListener?.invoke(false)

        val msgStop = "Stopping Tunnel service..."
        Log.i(tag, msgStop)
        AppLogger.log(msgStop)
        
        // Stop local proxy engine
        tunnelEngine?.stopEngine()

        // Close VPN interface
        try {
            vpnInterface?.close()
        } catch (e: Exception) {
            Log.e(tag, "Error closing VPN interface: ${e.message}")
        }
        vpnInterface = null

        downloadSpeed = "0.0 KB/s"
        uploadSpeed = "0.0 KB/s"
        statsListener?.invoke(downloadSpeed, uploadSpeed, totalDown, totalUp)

        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopTunnel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AAKAVORTEX Background Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the AAKAVORTEX proxy and VPN alive in the background."
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(title: String, content: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}

/**
 * Utility function to obtain current device Wi-Fi or LAN IPv4 address.
 */
fun getLocalWifiIpAddress(): String {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        for (intf in Collections.list(interfaces)) {
            val addrs = intf.inetAddresses
            for (addr in Collections.list(addrs)) {
                if (!addr.isLoopbackAddress && addr is Inet4Address) {
                    val ip = addr.hostAddress ?: ""
                    // Filter common local area network prefixes to ensure we show a correct Wi-Fi/LAN IP
                    if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                        return ip
                    }
                }
            }
        }
    } catch (e: SocketException) {
        Log.e("VpnEngineService", "Socket exception getting IP: ${e.message}")
    }
    return "192.168.1.15" // Fallback standard IP if offline/simulated
}
