package com.example

import android.os.Bundle
import android.widget.Toast
import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tunnel.AdvancedSettings
import com.example.ui.Tab
import com.example.ui.TunnelViewModel
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.DarkBg
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkGreyText
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.GlowGreen
import com.example.ui.theme.MutedBlue
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.TextLight

class MainActivity : ComponentActivity() {
    private val viewModel: TunnelViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        BottomNavBar(viewModel)
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DarkBg)
                            .padding(innerPadding)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            AppHeader()
                            
                            val currentTab by viewModel.currentTab.collectAsState()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 16.dp)
                            ) {
                                when (currentTab) {
                                    Tab.Home -> HomeScreen(viewModel)
                                    Tab.Logs -> LogsScreen(viewModel)
                                    Tab.Servers -> ServersScreen(viewModel)
                                    Tab.Advanced -> AdvancedScreen(viewModel)
                                    Tab.Settings -> SettingsScreen(viewModel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Scoped weight helpers are no longer needed

@Composable
fun AppHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "AAKAVORTEX",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = TextLight,
                letterSpacing = (-0.5).sp
            )
            Text(
                text = "HTTP-OBFS PROXY ENGINE",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MutedBlue,
                letterSpacing = 0.5.sp
            )
        }
        
        // Custom decorative account badge
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(DarkSurface, CircleShape)
                .border(1.dp, DarkBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Profile",
                tint = AccentBlue,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun HomeScreen(viewModel: TunnelViewModel) {
    val isConnected by viewModel.isConnected.collectAsState()
    val isVpnMode by viewModel.isVpnMode.collectAsState()
    val localIp by viewModel.localIp.collectAsState()
    val proxyPort by viewModel.proxyPort.collectAsState()
    val downloadSpeed by viewModel.downloadSpeed.collectAsState()
    val uploadSpeed by viewModel.uploadSpeed.collectAsState()
    val totalDownloaded by viewModel.totalDownloaded.collectAsState()
    val totalUploaded by viewModel.totalUploaded.collectAsState()
    val servers by viewModel.servers.collectAsState()

    fun formatBytes(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> "%.2f GB".format(gb)
            mb >= 1.0 -> "%.2f MB".format(mb)
            kb >= 1.0 -> "%.2f KB".format(kb)
            else -> "$bytes B"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Connection Status Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DarkBorder, RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(
                modifier = Modifier.padding(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "CURRENT STATUS",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MutedBlue,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isConnected) "Connected" else "Disconnected",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    
                    // Connected Status Glowing dot
                    val dotColor = if (isConnected) GlowGreen else Color(0xFF6B7280)
                    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                    val pulseScale by infiniteTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = if (isConnected) 1.5f else 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1000, easing = { it }),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "pulse_scale"
                    )
                    
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .scale(pulseScale)
                            .background(dotColor.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(dotColor, CircleShape)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Download/Upload speeds grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Download
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(DarkBg, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Text("DOWNLOAD", fontSize = 9.sp, color = MutedBlue, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = downloadSpeed,
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("Total: ${formatBytes(totalDownloaded)}", fontSize = 10.sp, color = TextLight)
                    }
                    
                    // Upload
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(DarkBg, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Text("UPLOAD", fontSize = 9.sp, color = MutedBlue, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uploadSpeed,
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("Total: ${formatBytes(totalUploaded)}", fontSize = 10.sp, color = TextLight)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 2. Mode Toggle Selector & LAN Info
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode Switcher Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkBorder, RoundedCornerShape(100.dp))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // VPN Mode Button
                val vpnBgColor by animateColorAsState(if (isVpnMode) AccentBlue else Color.Transparent)
                val vpnTextColor by animateColorAsState(if (isVpnMode) DarkBg else MutedBlue)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(100.dp))
                        .background(vpnBgColor)
                        .clickable { viewModel.toggleVpnMode(true) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "VPN MODE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = vpnTextColor
                    )
                }

                // Proxy Only Button
                val proxyBgColor by animateColorAsState(if (!isVpnMode) AccentBlue else Color.Transparent)
                val proxyTextColor by animateColorAsState(if (!isVpnMode) DarkBg else MutedBlue)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(100.dp))
                        .background(proxyBgColor)
                        .clickable { viewModel.toggleVpnMode(false) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "PROXY ONLY",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = proxyTextColor
                    )
                }
            }

            // LAN Sharing Gateway Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, DarkBorder, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(AccentBlue.copy(alpha = 0.1f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "LAN",
                            tint = AccentBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LAN SHARING GATEWAY",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MutedBlue,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = localIp,
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Box(
                                modifier = Modifier
                                    .background(DarkBg, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "PORT: $proxyPort",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentBlue
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Telemetry Stats Row
        val bypassedCount by viewModel.bypassedCount.collectAsState()
        val adaptiveDelayMs by viewModel.adaptiveDelayMs.collectAsState()
        val activeConnections by viewModel.activeConnections.collectAsState()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Bypass Counter
            Card(
                modifier = Modifier.weight(1f).border(1.dp, DarkBorder, RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("DIRECT BYPASS", fontSize = 9.sp, color = MutedBlue, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$bypassedCount reqs",
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
            }

            // Adaptive Delay
            Card(
                modifier = Modifier.weight(1f).border(1.dp, DarkBorder, RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("SERVER DELAY", fontSize = 9.sp, color = MutedBlue, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${adaptiveDelayMs}ms / Max",
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        // Active Connections Simple Info
        Card(
            modifier = Modifier.fillMaxWidth().border(1.dp, DarkBorder, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("ACTIVE CONNECTIONS: ${activeConnections.size}", fontSize = 10.sp, color = MutedBlue, fontWeight = FontWeight.Bold)
                if (activeConnections.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    activeConnections.take(3).forEach { conn ->
                        val vipIcon = if (conn.isVip) "🚀 " else ""
                        Text(
                            text = "$vipIcon[${conn.protocol}] ${conn.target}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextLight,
                            maxLines = 1
                        )
                    }
                    if (activeConnections.size > 3) {
                        Text("...and ${activeConnections.size - 3} more", fontSize = 10.sp, color = DarkGreyText)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 3. Central Power Action Ring Button
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 24.dp)
        ) {
            val context = LocalContext.current as Activity
            val vpnLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    viewModel.startConnection()
                } else {
                    Toast.makeText(context, "VPN Permission Denied", Toast.LENGTH_SHORT).show()
                }
            }
            
            val powerColor = if (isConnected) GlowGreen else AccentBlue
            Box(
                modifier = Modifier
                    .size(128.dp)
                    .clip(CircleShape)
                    .background(powerColor)
                    .clickable { 
                        if (isConnected) {
                            viewModel.stopConnection()
                        } else {
                            if (servers.isEmpty()) {
                                Toast.makeText(context, "Please add a server first", Toast.LENGTH_SHORT).show()
                            } else if (isVpnMode) {
                                val intent = VpnService.prepare(context)
                                if (intent != null) {
                                    vpnLauncher.launch(intent)
                                } else {
                                    viewModel.startConnection()
                                }
                            } else {
                                viewModel.startConnection()
                            }
                        }
                    }
                    .testTag("power_connect_button"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Power",
                        tint = DarkBg,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isConnected) "DISCONNECT" else "CONNECT",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = DarkBg,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Secure",
                    tint = DarkGreyText,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Reverse-Base64 Obfuscation Active",
                    fontSize = 11.sp,
                    color = DarkGreyText
                )
            }
        }
    }
}

@Composable
fun LogsScreen(viewModel: TunnelViewModel) {
    val logs by viewModel.logs.collectAsState()
    val scrollState = rememberScrollState()

    // Auto-scroll to bottom
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            scrollState.animateScrollTo(0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp)
    ) {
        Text(
            text = "SYSTEM LOGS",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MutedBlue,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        Card(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, DarkBorder, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(16.dp)
            ) {
                if (logs.isEmpty()) {
                    Text(
                        text = "No logs yet...",
                        fontSize = 12.sp,
                        color = DarkGreyText,
                        fontFamily = FontFamily.Monospace
                    )
                } else {
                    logs.forEach { logLine ->
                        Text(
                            text = logLine,
                            fontSize = 10.sp,
                            color = TextLight,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(vertical = 2.dp),
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ServersScreen(viewModel: TunnelViewModel) {
    val servers by viewModel.servers.collectAsState()
    
    var urlInput by remember { mutableStateOf("") }
    var tokenInput by remember { mutableStateOf("") }
    var editingServerId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Form to add/edit server
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DarkBorder, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (editingServerId != null) "EDIT SERVER GATEWAY" else "ADD SERVER GATEWAY",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentBlue,
                    letterSpacing = 0.5.sp
                )

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Server Gateway URL") },
                    placeholder = { Text("https://example.com/tunnel.php") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = DarkBorder,
                        focusedLabelColor = AccentBlue,
                        unfocusedLabelColor = DarkGreyText,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("server_url_input")
                )

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Security Access Token") },
                    placeholder = { Text("vortex_tok_xxxx") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = DarkBorder,
                        focusedLabelColor = AccentBlue,
                        unfocusedLabelColor = DarkGreyText,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("server_token_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (editingServerId != null) {
                        Button(
                            onClick = {
                                editingServerId = null
                                urlInput = ""
                                tokenInput = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DarkBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = Color.White)
                        }
                    }

                    val context = LocalContext.current
                    Button(
                        onClick = {
                            if (urlInput.isEmpty() || tokenInput.isEmpty()) {
                                Toast.makeText(context, "Please fill in all inputs", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val curId = editingServerId
                            if (curId != null) {
                                viewModel.updateServer(curId, urlInput, tokenInput)
                                editingServerId = null
                            } else {
                                viewModel.addServer(urlInput, tokenInput)
                            }
                            urlInput = ""
                            tokenInput = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        modifier = Modifier.weight(1f).testTag("save_server_button")
                    ) {
                        Text(
                            text = if (editingServerId != null) "Save Changes" else "Add Server",
                            color = DarkBg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "SERVER POOL (${servers.size})",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MutedBlue,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (servers.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface)
                    ) {
                        Text(
                            text = "No active servers. Add one above to connect.",
                            color = DarkGreyText,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(16.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(servers) { server ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = server.url,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row {
                                    Text("TOKEN: ", fontSize = 10.sp, color = MutedBlue, fontWeight = FontWeight.Bold)
                                    Text(
                                        server.token,
                                        fontSize = 10.sp,
                                        color = AccentBlue,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            Row {
                                IconButton(onClick = {
                                    editingServerId = server.id
                                    urlInput = server.url
                                    tokenInput = server.token
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MutedBlue)
                                }
                                IconButton(onClick = { viewModel.deleteServer(server.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF9A9A))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdvancedScreen(viewModel: TunnelViewModel) {
    val adv by viewModel.advancedSettings.collectAsState()

    var maxPoolConn by remember(adv) { mutableStateOf(adv.maxPoolConnections.toString()) }
    var maxAdaptDelay by remember(adv) { mutableStateOf(adv.maxAdaptiveDelay.toString()) }
    var idleTime by remember(adv) { mutableStateOf(adv.idleTimeout.toString()) }
    var maxUptime by remember(adv) { mutableStateOf(adv.maxTunnelUptime.toString()) }
    var lowTrafficTime by remember(adv) { mutableStateOf(adv.lowTrafficTimeout.toString()) }
    var lowTrafficThreshold by remember(adv) { mutableStateOf(adv.lowTrafficThresholdMb.toString()) }
    var activeTransferThreshold by remember(adv) { mutableStateOf(adv.activeTransferThresholdKbps.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DarkBorder, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ADVANCED TUNNEL METRICS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentBlue,
                    letterSpacing = 0.5.sp
                )

                AdvancedInputField(
                    value = maxPoolConn,
                    onValueChange = { maxPoolConn = it },
                    label = "Max Pool Connections",
                    tag = "adv_max_pool"
                )

                AdvancedInputField(
                    value = maxAdaptDelay,
                    onValueChange = { maxAdaptDelay = it },
                    label = "Max Adaptive Delay (ms)",
                    tag = "adv_max_delay"
                )

                AdvancedInputField(
                    value = idleTime,
                    onValueChange = { idleTime = it },
                    label = "Idle Connection Timeout (s)",
                    tag = "adv_idle_timeout"
                )

                AdvancedInputField(
                    value = maxUptime,
                    onValueChange = { maxUptime = it },
                    label = "Max Tunnel Uptime (s)",
                    tag = "adv_max_uptime"
                )

                AdvancedInputField(
                    value = lowTrafficTime,
                    onValueChange = { lowTrafficTime = it },
                    label = "Low Traffic Timeout (s)",
                    tag = "adv_low_traffic"
                )

                AdvancedInputField(
                    value = lowTrafficThreshold,
                    onValueChange = { lowTrafficThreshold = it },
                    label = "Low Traffic Threshold (MB)",
                    tag = "adv_low_threshold"
                )

                AdvancedInputField(
                    value = activeTransferThreshold,
                    onValueChange = { activeTransferThreshold = it },
                    label = "VIP Active Watchdog Threshold (KB/s)",
                    tag = "adv_active_threshold"
                )

                val context = LocalContext.current
                Button(
                    onClick = {
                        val mPool = maxPoolConn.toIntOrNull() ?: adv.maxPoolConnections
                        val mDelay = maxAdaptDelay.toIntOrNull() ?: adv.maxAdaptiveDelay
                        val iTime = idleTime.toIntOrNull() ?: adv.idleTimeout
                        val mUp = maxUptime.toIntOrNull() ?: adv.maxTunnelUptime
                        val lTime = lowTrafficTime.toIntOrNull() ?: adv.lowTrafficTimeout
                        val lThresh = lowTrafficThreshold.toFloatOrNull() ?: adv.lowTrafficThresholdMb
                        val aThresh = activeTransferThreshold.toFloatOrNull() ?: adv.activeTransferThresholdKbps

                        val newSettings = AdvancedSettings(
                            maxPoolConnections = mPool,
                            maxAdaptiveDelay = mDelay,
                            idleTimeout = iTime,
                            maxTunnelUptime = mUp,
                            lowTrafficTimeout = lTime,
                            lowTrafficThresholdMb = lThresh,
                            activeTransferThresholdKbps = aThresh
                        )
                        viewModel.updateAdvancedSettings(newSettings)
                        Toast.makeText(context, "Advanced configuration updated", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("save_adv_settings")
                ) {
                    Text("Save Advanced Configuration", color = DarkBg, fontWeight = FontWeight.Bold)
                }
            }
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DarkBorder, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "CUSTOM BYPASS RULES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentBlue,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "Enter domains, keywords, or IPs (one per line) to bypass the tunnel.",
                    fontSize = 10.sp,
                    color = TextLight,
                    lineHeight = 14.sp
                )
                
                val customRules by viewModel.customRules.collectAsState()
                var currentRules by remember(customRules) { mutableStateOf(customRules) }

                OutlinedTextField(
                    value = currentRules,
                    onValueChange = { currentRules = it },
                    modifier = Modifier.fillMaxWidth().height(150.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = DarkBg,
                        unfocusedContainerColor = DarkBg,
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = DarkBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = TextLight
                    ),
                    textStyle = TextStyle(fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                )

                val context = LocalContext.current
                Button(
                    onClick = {
                        viewModel.saveCustomRules(currentRules)
                        Toast.makeText(context, "Custom rules updated", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("save_custom_rules")
                ) {
                    Text("Save Bypass Rules", color = DarkBg, fontWeight = FontWeight.Bold)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun AdvancedInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AccentBlue,
            unfocusedBorderColor = DarkBorder,
            focusedLabelColor = AccentBlue,
            unfocusedLabelColor = DarkGreyText,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White
        ),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

@Composable
fun SettingsScreen(viewModel: TunnelViewModel) {
    val proxyPort by viewModel.proxyPort.collectAsState()
    var portInput by remember(proxyPort) { mutableStateOf(proxyPort.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DarkBorder, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "GLOBAL PROXY CONFIGURATION",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentBlue,
                    letterSpacing = 0.5.sp
                )

                OutlinedTextField(
                    value = portInput,
                    onValueChange = { portInput = it },
                    label = { Text("Local Binding Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = DarkBorder,
                        focusedLabelColor = AccentBlue,
                        unfocusedLabelColor = DarkGreyText,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("settings_port_input")
                )

                val context = LocalContext.current
                Button(
                    onClick = {
                        val port = portInput.toIntOrNull()
                        if (port == null || port < 1024 || port > 65535) {
                            Toast.makeText(context, "Invalid port. Must be between 1024 and 65535.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        viewModel.updateProxyPort(port)
                        Toast.makeText(context, "Binding port updated to $port", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("save_settings_button")
                ) {
                    Text("Save Port Settings", color = DarkBg, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun BottomNavBar(viewModel: TunnelViewModel) {
    val currentTab by viewModel.currentTab.collectAsState()

    HorizontalDivider(color = DarkBorder, thickness = 1.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DarkBg)
            .navigationBarsPadding()
            .height(80.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavBarItem(
            icon = Icons.Default.Home,
            label = "Home",
            isSelected = currentTab == Tab.Home,
            onClick = { viewModel.selectTab(Tab.Home) }
        )
        NavBarItem(
            icon = Icons.Default.Info, // Use Info icon for logs
            label = "Logs",
            isSelected = currentTab == Tab.Logs,
            onClick = { viewModel.selectTab(Tab.Logs) }
        )
        NavBarItem(
            icon = Icons.AutoMirrored.Filled.List,
            label = "Servers",
            isSelected = currentTab == Tab.Servers,
            onClick = { viewModel.selectTab(Tab.Servers) }
        )
        NavBarItem(
            icon = Icons.Default.Build,
            label = "Advanced",
            isSelected = currentTab == Tab.Advanced,
            onClick = { viewModel.selectTab(Tab.Advanced) }
        )
        NavBarItem(
            icon = Icons.Default.Settings,
            label = "Settings",
            isSelected = currentTab == Tab.Settings,
            onClick = { viewModel.selectTab(Tab.Settings) }
        )
    }
}

@Composable
fun NavBarItem(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    
    Column(
        modifier = Modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null, // No standard large ripple, custom indicator is self-contained
                onClick = onClick
            )
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val pillBgColor by animateColorAsState(if (isSelected) AccentBlue else Color.Transparent)
        val pillIconColor by animateColorAsState(if (isSelected) DarkBg else TextLight)
        
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(32.dp)
                .clip(CircleShape)
                .background(pillBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = pillIconColor,
                modifier = Modifier.size(20.dp)
            )
        }
        
        Spacer(modifier = Modifier.height(4.dp))
        
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) AccentBlue else DarkGreyText
        )
    }
}
