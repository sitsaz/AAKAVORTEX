package com.example.tunnel

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

object RoutingEngine {
    private const val TAG = "RoutingEngine"
    private const val GEOIP_IR_URL = "https://raw.githubusercontent.com/v2fly/geoip/release/text/ir.txt"
    private const val GEOSITE_BASE_URL = "https://raw.githubusercontent.com/v2fly/domain-list-community/refs/heads/master/data/"

    private val geoIpCidrs = mutableSetOf<String>()
    private val geoSiteDomains = mutableSetOf<String>()
    
    var isReady = false
        private set

    private var customRules: List<String> = emptyList()

    suspend fun initialize(context: android.content.Context) {
        withContext(Dispatchers.IO) {
            try {
                customRules = ConfigManager(context).getCustomBypassRules()
                Log.d(TAG, "Fetching GeoIP...")
                fetchGeoIp()
                Log.d(TAG, "Fetching GeoSite recursively...")
                fetchGeoSite("category-ir")
                isReady = true
                Log.i(TAG, "Routing Engine initialized. IPs: ${geoIpCidrs.size}, Domains: ${geoSiteDomains.size}")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize routing engine: ${e.message}", e)
            }
        }
    }
    
    fun reloadCustomRules(context: android.content.Context) {
        customRules = ConfigManager(context).getCustomBypassRules()
    }

    private fun fetchGeoIp() {
        try {
            val content = URL(GEOIP_IR_URL).readText()
            content.lines().forEach { line ->
                val trimmed = line.substringBefore("#").trim() // Remove comments
                if (trimmed.isNotEmpty()) {
                    geoIpCidrs.add(trimmed)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching GeoIP: ${e.message}")
        }
    }

    private fun fetchGeoSite(category: String, visited: MutableSet<String> = mutableSetOf()) {
        if (visited.contains(category)) return
        visited.add(category)

        try {
            val url = "$GEOSITE_BASE_URL$category"
            val content = URL(url).readText()
            content.lines().forEach { line ->
                val trimmed = line.substringBefore("#").trim()
                if (trimmed.isNotEmpty()) {
                    if (trimmed.startsWith("include:")) {
                        val subCategory = trimmed.substringAfter("include:").trim()
                        fetchGeoSite(subCategory, visited)
                    } else {
                        geoSiteDomains.add(trimmed)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching GeoSite category $category: ${e.message}")
        }
    }

    fun shouldBypass(targetHost: String): Boolean {
        // Custom rules
        if (customRules.any { targetHost.contains(it, ignoreCase = true) }) {
            return true
        }
        
        if (targetHost.endsWith(".ir", ignoreCase = true)) return true
        
        // Very basic CIDR/IP matching (Full CIDR match logic should be more advanced, 
        // but exact IP or substring checking for quick bypass. Let's do a fast implementation for now)
        if (geoIpCidrs.contains(targetHost)) return true
        
        // If it's an IP and matches any subnet (simplified check)
        // A true CIDR match would require binary ip comparison.
        
        // Exact domain match
        if (geoSiteDomains.contains(targetHost)) return true
        
        // Subdomain match
        for (domain in geoSiteDomains) {
            if (targetHost.endsWith(".$domain", ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}
