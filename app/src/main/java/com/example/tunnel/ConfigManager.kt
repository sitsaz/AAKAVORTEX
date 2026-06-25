package com.example.tunnel

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class TunnelServer(
    val id: String,
    val url: String,
    val token: String
)

data class AdvancedSettings(
    val maxPoolConnections: Int = 30,
    val maxAdaptiveDelay: Int = 1000, // ms
    val idleTimeout: Int = 8, // seconds
    val maxTunnelUptime: Int = 3600, // seconds
    val lowTrafficTimeout: Int = 10, // seconds
    val lowTrafficThresholdMb: Float = 0.1f,
    val activeTransferThresholdKbps: Float = 10.0f
)

class ConfigManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("tunnel_vortex_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_SERVERS = "servers_pool"
        private const val KEY_PROXY_PORT = "proxy_port"
        private const val KEY_MODE_VPN = "mode_vpn"
        
        private const val KEY_MAX_POOL = "max_pool_connections"
        private const val KEY_MAX_DELAY = "max_adaptive_delay"
        private const val KEY_IDLE_TIMEOUT = "idle_timeout"
        private const val KEY_MAX_UPTIME = "max_tunnel_uptime"
        private const val KEY_LOW_TRAFFIC_TIMEOUT = "low_traffic_timeout"
        private const val KEY_LOW_TRAFFIC_THRESHOLD = "low_traffic_threshold_mb"
        private const val KEY_ACTIVE_THRESHOLD = "active_transfer_threshold_kbps"
    }

    // Default servers pool if empty
    fun getServers(): List<TunnelServer> {
        val serversJson = prefs.getString(KEY_SERVERS, null)
        if (serversJson.isNullOrEmpty()) {
            return emptyList()
        }
        val list = mutableListOf<TunnelServer>()
        try {
            val array = JSONArray(serversJson)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    TunnelServer(
                        id = obj.optString("id", System.currentTimeMillis().toString() + "_" + i),
                        url = obj.getString("url"),
                        token = obj.getString("token")
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun saveServers(servers: List<TunnelServer>) {
        val array = JSONArray()
        for (server in servers) {
            val obj = JSONObject()
            obj.put("id", server.id)
            obj.put("url", server.url)
            obj.put("token", server.token)
            array.put(obj)
        }
        prefs.edit().putString(KEY_SERVERS, array.toString()).apply()
    }

    fun getProxyPort(): Int {
        return prefs.getInt(KEY_PROXY_PORT, 8080)
    }

    fun saveProxyPort(port: Int) {
        prefs.edit().putInt(KEY_PROXY_PORT, port).apply()
    }

    fun isVpnMode(): Boolean {
        return prefs.getBoolean(KEY_MODE_VPN, false)
    }

    fun saveVpnMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MODE_VPN, enabled).apply()
    }

    fun getAdvancedSettings(): AdvancedSettings {
        return AdvancedSettings(
            maxPoolConnections = prefs.getInt(KEY_MAX_POOL, 30),
            maxAdaptiveDelay = prefs.getInt(KEY_MAX_DELAY, 1000),
            idleTimeout = prefs.getInt(KEY_IDLE_TIMEOUT, 8),
            maxTunnelUptime = prefs.getInt(KEY_MAX_UPTIME, 3600),
            lowTrafficTimeout = prefs.getInt(KEY_LOW_TRAFFIC_TIMEOUT, 10),
            lowTrafficThresholdMb = prefs.getFloat(KEY_LOW_TRAFFIC_THRESHOLD, 0.1f),
            activeTransferThresholdKbps = prefs.getFloat(KEY_ACTIVE_THRESHOLD, 10.0f)
        )
    }

    fun saveAdvancedSettings(settings: AdvancedSettings) {
        prefs.edit().apply {
            putInt(KEY_MAX_POOL, settings.maxPoolConnections)
            putInt(KEY_MAX_DELAY, settings.maxAdaptiveDelay)
            putInt(KEY_IDLE_TIMEOUT, settings.idleTimeout)
            putInt(KEY_MAX_UPTIME, settings.maxTunnelUptime)
            putInt(KEY_LOW_TRAFFIC_TIMEOUT, settings.lowTrafficTimeout)
            putFloat(KEY_LOW_TRAFFIC_THRESHOLD, settings.lowTrafficThresholdMb)
            putFloat(KEY_ACTIVE_THRESHOLD, settings.activeTransferThresholdKbps)
            apply()
        }
    }
    
    fun getCustomBypassRules(): List<String> {
        return prefs.getStringSet("custom_bypass_rules", emptySet())?.toList() ?: emptyList()
    }
    
    fun saveCustomBypassRules(rules: List<String>) {
        prefs.edit().putStringSet("custom_bypass_rules", rules.toSet()).apply()
    }
}
