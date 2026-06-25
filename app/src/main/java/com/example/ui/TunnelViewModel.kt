package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import com.example.tunnel.AdvancedSettings
import com.example.tunnel.AppLogger
import com.example.tunnel.ConfigManager
import com.example.tunnel.TunnelServer
import com.example.tunnel.VpnEngineService
import com.example.tunnel.getLocalWifiIpAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope
import com.example.tunnel.Telemetry
import java.util.UUID

enum class Tab {
    Home,
    Logs,
    Servers,
    Advanced,
    Settings
}

class TunnelViewModel(application: Application) : AndroidViewModel(application) {
    private val configManager = ConfigManager(application)

    // Current Tab
    private val _currentTab = MutableStateFlow(Tab.Home)
    val currentTab: StateFlow<Tab> = _currentTab.asStateFlow()

    // Connection State
    private val _isConnected = MutableStateFlow(VpnEngineService.isServiceRunning)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    // Download/Upload speeds
    private val _downloadSpeed = MutableStateFlow(VpnEngineService.downloadSpeed)
    val downloadSpeed: StateFlow<String> = _downloadSpeed.asStateFlow()

    private val _uploadSpeed = MutableStateFlow(VpnEngineService.uploadSpeed)
    val uploadSpeed: StateFlow<String> = _uploadSpeed.asStateFlow()

    // Modes
    private val _isVpnMode = MutableStateFlow(configManager.isVpnMode())
    val isVpnMode: StateFlow<Boolean> = _isVpnMode.asStateFlow()

    // LAN sharing parameters
    private val _localIp = MutableStateFlow(getLocalWifiIpAddress())
    val localIp: StateFlow<String> = _localIp.asStateFlow()

    private val _proxyPort = MutableStateFlow(configManager.getProxyPort())
    val proxyPort: StateFlow<Int> = _proxyPort.asStateFlow()

    // Config Pools
    private val _servers = MutableStateFlow(configManager.getServers())
    val servers: StateFlow<List<TunnelServer>> = _servers.asStateFlow()

    private val _advancedSettings = MutableStateFlow(configManager.getAdvancedSettings())
    val advancedSettings: StateFlow<AdvancedSettings> = _advancedSettings.asStateFlow()
    
    private val _customRules = MutableStateFlow(configManager.getCustomBypassRules().joinToString("\n"))
    val customRules: StateFlow<String> = _customRules.asStateFlow()
    
    fun saveCustomRules(rules: String) {
        val list = rules.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        configManager.saveCustomBypassRules(list)
        _customRules.value = list.joinToString("\n")
        com.example.tunnel.RoutingEngine.reloadCustomRules(getApplication<Application>())
    }

    val logs: StateFlow<List<String>> = AppLogger.logs

    // UI Stats from Telemetry
    private val _bypassedCount = MutableStateFlow(0)
    val bypassedCount: StateFlow<Int> = _bypassedCount.asStateFlow()

    private val _activeConnections = MutableStateFlow<List<com.example.tunnel.ActiveConnectionInfo>>(emptyList())
    val activeConnections: StateFlow<List<com.example.tunnel.ActiveConnectionInfo>> = _activeConnections.asStateFlow()

    private val _adaptiveDelayMs = MutableStateFlow(500)
    val adaptiveDelayMs: StateFlow<Int> = _adaptiveDelayMs.asStateFlow()

    private val _totalDownloaded = MutableStateFlow(0L)
    val totalDownloaded: StateFlow<Long> = _totalDownloaded.asStateFlow()

    private val _totalUploaded = MutableStateFlow(0L)
    val totalUploaded: StateFlow<Long> = _totalUploaded.asStateFlow()

    init {
        // Register listeners to static service states so UI updates dynamically
        VpnEngineService.registerStateListener { connected ->
            _isConnected.value = connected
            _localIp.value = getLocalWifiIpAddress()
        }
        VpnEngineService.registerStatsListener { down, up, totDown, totUp ->
            _downloadSpeed.value = down
            _uploadSpeed.value = up
            _totalDownloaded.value = totDown
            _totalUploaded.value = totUp
        }
        
        // Start polling Telemetry
        viewModelScope.launch {
            while (true) {
                if (_isConnected.value) {
                    _bypassedCount.value = Telemetry.bypassedCount.get()
                    _adaptiveDelayMs.value = Telemetry.adaptiveDelayMs
                    _activeConnections.value = Telemetry.activeConnections.values.toList()
                }
                delay(1000)
            }
        }
    }

    fun selectTab(tab: Tab) {
        _currentTab.value = tab
    }

    fun toggleVpnMode(vpnEnabled: Boolean) {
        configManager.saveVpnMode(vpnEnabled)
        _isVpnMode.value = vpnEnabled
    }

    fun updateProxyPort(port: Int) {
        configManager.saveProxyPort(port)
        _proxyPort.value = port
    }

    fun startConnection() {
        val context = getApplication<Application>()
        val intent = Intent(context, VpnEngineService::class.java).apply {
            action = VpnEngineService.ACTION_START
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun stopConnection() {
        val context = getApplication<Application>()
        val intent = Intent(context, VpnEngineService::class.java).apply {
            action = VpnEngineService.ACTION_STOP
        }
        context.startService(intent)
    }

    // --- Server Pool Management ---
    fun addServer(url: String, token: String) {
        val current = _servers.value.toMutableList()
        current.add(TunnelServer(UUID.randomUUID().toString(), url, token))
        configManager.saveServers(current)
        _servers.value = current
    }

    fun updateServer(id: String, url: String, token: String) {
        val current = _servers.value.map {
            if (it.id == id) TunnelServer(id, url, token) else it
        }
        configManager.saveServers(current)
        _servers.value = current
    }

    fun deleteServer(id: String) {
        val current = _servers.value.filter { it.id != id }
        configManager.saveServers(current)
        _servers.value = current
    }

    // --- Advanced Settings ---
    fun updateAdvancedSettings(settings: AdvancedSettings) {
        configManager.saveAdvancedSettings(settings)
        _advancedSettings.value = settings
    }
}
