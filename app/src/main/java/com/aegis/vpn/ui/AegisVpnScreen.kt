package com.aegis.vpn.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aegis.vpn.model.DnsProvider
import com.aegis.vpn.model.DnsQueryLog
import com.aegis.vpn.model.VpnMode
import com.aegis.vpn.model.VpnStats
import com.aegis.vpn.model.VpnStatus
import com.aegis.vpn.model.WireGuardProfile
import com.aegis.vpn.ui.theme.Amber400
import com.aegis.vpn.ui.theme.Emerald400
import com.aegis.vpn.ui.theme.Rose400
import com.aegis.vpn.ui.theme.Sky400
import com.aegis.vpn.ui.theme.Slate700
import com.aegis.vpn.ui.theme.Slate800
import com.aegis.vpn.ui.theme.Slate900
import com.aegis.vpn.ui.theme.Slate950
import com.aegis.vpn.ui.theme.TextSecondary
import com.aegis.vpn.vpn.WireGuardManager
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AegisVpnScreen(
    viewModel: MainViewModel,
    onRequestConnect: () -> Unit,
    onRequestDisconnect: () -> Unit,
    onImportConfFile: () -> Unit
) {
    val status by viewModel.status.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val dnsProvider by viewModel.dnsProvider.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val dnsLogs by viewModel.dnsLogs.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val selectedProfileId by viewModel.selectedProfileId.collectAsState()
    val elapsedSeconds by viewModel.elapsedSeconds.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    var showAddProfileDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Slate950
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                HeaderBar(status = status)
            }

            item {
                val isLocked = status == VpnStatus.CONNECTED || status == VpnStatus.CONNECTING
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    VpnMode.entries.forEachIndexed { index, entry ->
                        SegmentedButton(
                            selected = mode == entry,
                            onClick = { if (!isLocked) viewModel.selectMode(entry) },
                            enabled = !isLocked,
                            shape = SegmentedButtonDefaults.itemShape(index, VpnMode.entries.size),
                            icon = {
                                Icon(
                                    imageVector = if (entry == VpnMode.ENCRYPTED_DNS) Icons.Rounded.Dns else Icons.Rounded.VpnKey,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        ) {
                            Text(entry.label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                ConnectionHeroCard(
                    status = status,
                    mode = mode,
                    dnsProvider = dnsProvider,
                    activeProfile = profiles.firstOrNull { it.id == selectedProfileId },
                    elapsedSeconds = elapsedSeconds,
                    errorMessage = errorMessage,
                    onToggle = {
                        if (status == VpnStatus.CONNECTED || status == VpnStatus.CONNECTING) {
                            onRequestDisconnect()
                        } else {
                            onRequestConnect()
                        }
                    }
                )
            }

            item {
                StatsRow(mode = mode, stats = stats)
            }

            if (mode == VpnMode.ENCRYPTED_DNS) {
                item {
                    Text(
                        text = "Encrypted DNS Upstream (DoH)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(DnsProvider.entries) { provider ->
                    DnsProviderCard(
                        provider = provider,
                        selected = dnsProvider == provider,
                        onClick = { viewModel.selectDnsProvider(provider) }
                    )
                }
                item {
                    DnsLogCard(
                        logs = dnsLogs,
                        onClear = { viewModel.clearLogs() }
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "WireGuard Profiles",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onImportConfFile) {
                                Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import")
                            }
                            Button(onClick = { showAddProfileDialog = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New")
                            }
                        }
                    }
                }

                if (profiles.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            border = BorderStroke(1.dp, Slate800),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Rounded.VpnKey,
                                    contentDescription = null,
                                    tint = Sky400,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "No WireGuard Profiles Yet",
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Import a .conf file or tap New to paste/create a WireGuard tunnel config.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                } else {
                    items(profiles, key = { it.id }) { profile ->
                        WireGuardProfileCard(
                            profile = profile,
                            selected = profile.id == selectedProfileId,
                            onSelect = { viewModel.selectProfile(profile.id) },
                            onDelete = { viewModel.deleteProfile(profile.id) }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    if (showAddProfileDialog) {
        AddWireGuardProfileDialog(
            onDismiss = { showAddProfileDialog = false },
            onSave = { name, config ->
                viewModel.addOrUpdateProfile(name, config)
            }
        )
    }
}

@Composable
private fun HeaderBar(status: VpnStatus) {
    val badgeColor by animateColorAsState(
        targetValue = when (status) {
            VpnStatus.CONNECTED -> Emerald400
            VpnStatus.CONNECTING -> Amber400
            VpnStatus.ERROR -> Rose400
            VpnStatus.DISCONNECTED -> TextSecondary
        },
        label = "badgeColor"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Slate800),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = Sky400,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "Aegis VPN",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Encrypted Tunnel & DNS Shield",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        Surface(
            color = badgeColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
        ) {
            Text(
                text = status.name,
                color = badgeColor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun ConnectionHeroCard(
    status: VpnStatus,
    mode: VpnMode,
    dnsProvider: DnsProvider,
    activeProfile: WireGuardProfile?,
    elapsedSeconds: Long,
    errorMessage: String?,
    onToggle: () -> Unit
) {
    val accent by animateColorAsState(
        targetValue = when (status) {
            VpnStatus.CONNECTED -> Emerald400
            VpnStatus.CONNECTING -> Amber400
            VpnStatus.ERROR -> Rose400
            VpnStatus.DISCONNECTED -> Sky400
        },
        label = "heroAccent"
    )

    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (status == VpnStatus.CONNECTED || status == VpnStatus.CONNECTING) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(144.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.25f), Color.Transparent)
                        )
                    )
            ) {
                Surface(
                    onClick = onToggle,
                    shape = CircleShape,
                    color = Slate800,
                    border = BorderStroke(3.dp, accent),
                    modifier = Modifier.size(112.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Toggle VPN",
                            tint = accent,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when (status) {
                                VpnStatus.CONNECTED -> "STOP"
                                VpnStatus.CONNECTING -> "..."
                                else -> "START"
                            },
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = when (status) {
                    VpnStatus.CONNECTED -> "Protected • ${formatDuration(elapsedSeconds)}"
                    VpnStatus.CONNECTING -> "Establishing secure tunnel..."
                    VpnStatus.ERROR -> "Connection Failed"
                    VpnStatus.DISCONNECTED -> "Tap to Connect"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (status == VpnStatus.ERROR) Rose400 else MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(4.dp))

            val subtitle = when (mode) {
                VpnMode.ENCRYPTED_DNS -> "Mode: ${dnsProvider.displayName} DNS-over-HTTPS"
                VpnMode.WIREGUARD -> activeProfile?.let { "Profile: ${it.name}" } ?: "No WireGuard profile selected"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errorMessage,
                    color = Rose400,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun StatsRow(mode: VpnMode, stats: VpnStats) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatBox(
            label = "Downloaded",
            value = formatBytes(stats.rxBytes),
            modifier = Modifier.weight(1f)
        )
        StatBox(
            label = "Uploaded",
            value = formatBytes(stats.txBytes),
            modifier = Modifier.weight(1f)
        )
        StatBox(
            label = if (mode == VpnMode.ENCRYPTED_DNS) "DNS Queries" else "Tunnel",
            value = if (mode == VpnMode.ENCRYPTED_DNS) stats.queriesHandled.toString() else "WireGuard",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        border = BorderStroke(1.dp, Slate800),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DnsProviderCard(
    provider: DnsProvider,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = if (selected) Slate800 else Slate900),
        border = BorderStroke(1.dp, if (selected) Sky400 else Slate800),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = if (selected) Sky400 else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(provider.displayName, fontWeight = FontWeight.SemiBold)
                Text(provider.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Sky400)
            }
        }
    }
}

@Composable
private fun DnsLogCard(logs: List<DnsQueryLog>, onClear: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        border = BorderStroke(1.dp, Slate800),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Live DNS Query Log", fontWeight = FontWeight.SemiBold)
                if (logs.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("Clear") }
                }
            }
            if (logs.isEmpty()) {
                Text(
                    "Connect Encrypted DNS to inspect resolved queries in real time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                logs.take(15).forEach { log ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = log.domain,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${log.queryType} • ${log.latencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (log.ok) Emerald400 else Rose400
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WireGuardProfileCard(
    profile: WireGuardProfile,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = if (selected) Slate800 else Slate900),
        border = BorderStroke(1.dp, if (selected) Sky400 else Slate800),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.name, fontWeight = FontWeight.SemiBold)
                val meta = listOf(profile.endpoint, profile.address)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete profile", tint = TextSecondary)
            }
        }
    }
}

@Composable
private fun AddWireGuardProfileDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Result<WireGuardProfile>
) {
    var name by remember { mutableStateOf("My WireGuard Server") }
    var configText by remember {
        mutableStateOf(
            """
            [Interface]
            PrivateKey = 
            Address = 10.0.0.2/32
            DNS = 1.1.1.1

            [Peer]
            PublicKey = 
            Endpoint = example.com:51820
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
            """.trimIndent()
        )
    }
    var generatedPublicKey by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate900,
        title = { Text("New WireGuard Profile", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val (priv, pub) = WireGuardManager.generateKeyPair()
                            generatedPublicKey = pub
                            configText = if (configText.contains("PrivateKey")) {
                                configText.replace(Regex("PrivateKey\\s*=.*"), "PrivateKey = $priv")
                            } else {
                                "[Interface]\nPrivateKey = $priv\n$configText"
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Generate Keys")
                    }
                    if (generatedPublicKey != null) {
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(generatedPublicKey!!))
                            }
                        ) {
                            Text("Copy PubKey")
                        }
                    }
                }
                OutlinedTextField(
                    value = configText,
                    onValueChange = {
                        configText = it
                        errorText = null
                    },
                    label = { Text("WireGuard .conf") },
                    minLines = 7,
                    maxLines = 11,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(errorText!!, color = Rose400, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = Sky400, contentColor = Slate950),
                onClick = {
                    val res = onSave(name, configText)
                    if (res.isSuccess) {
                        onDismiss()
                    } else {
                        errorText = res.exceptionOrNull()?.message ?: "Invalid WireGuard config"
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
