package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GameMode
import com.example.lan.DiscoveredLanRoom
import com.example.lan.LanRoomSnapshot
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonPrimaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalBackground
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.AegisTeal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EliminationCrimson
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SteelSlate

@Composable
fun OfflineHubScreen(
    callsign: String,
    onCallsignChange: (String) -> Unit,
    onSoloPractice: () -> Unit,
    onHostLanRoom: () -> Unit,
    onJoinLanRoom: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Offline Arena",
                subtitle = "Solo & Local Wi-Fi / Hotspot LAN",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    GlassCard(borderColor = NeonCyan.copy(alpha = 0.45f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Router, contentDescription = null, tint = NeonCyan)
                            Column {
                                Text(
                                    text = "MINI MILITIA STYLE LAN PLAY",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NeonCyan
                                )
                                Text(
                                    text = "Turn on Hotspot on one phone & connect friends to it (or use the same Wi-Fi). Zero internet or login needed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSlate
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = callsign,
                            onValueChange = { onCallsignChange(it.take(18)) },
                            label = { Text("Your Callsign") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonCyan,
                                unfocusedBorderColor = GlassBorder,
                                focusedTextColor = IceWhite,
                                unfocusedTextColor = IceWhite,
                                focusedLabelColor = NeonCyan,
                                unfocusedLabelColor = SteelSlate
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offline_callsign_input")
                        )
                    }
                }

                item {
                    GlassCard(
                        borderColor = NeonCyan,
                        onClick = onHostLanRoom,
                        modifier = Modifier.testTag("offline_host_lan_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NeonCyan.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.AddCircle, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(28.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("CREATE OFFLINE ROOM", style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                    StatusBadge(text = "HOST", color = NeonCyan)
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Generate a Room Code & share it with 2–4 friends on Wi-Fi or Hotspot.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSlate
                                )
                            }
                        }
                    }
                }

                item {
                    GlassCard(
                        borderColor = AegisTeal,
                        onClick = onJoinLanRoom,
                        modifier = Modifier.testTag("offline_join_lan_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AegisTeal.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Wifi, contentDescription = null, tint = AegisTeal, modifier = Modifier.size(28.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("JOIN OFFLINE ROOM", style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                    StatusBadge(text = "SCAN", color = AegisTeal)
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Auto-discover nearby LAN rooms or enter the friend's Room Code & IP.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSlate
                                )
                            }
                        }
                    }
                }

                item {
                    GlassCard(
                        borderColor = ElectricBlue.copy(alpha = 0.7f),
                        onClick = onSoloPractice,
                        modifier = Modifier.testTag("offline_solo_practice_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ElectricBlue.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(28.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SOLO PRACTICE", style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Fight moving virtual bot drones in live AR or simulated grid.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSlate
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LanHostSetupScreen(
    localIp: String,
    onLaunchHost: (GameMode, Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val modes = remember { listOf(GameMode.DUEL_1V1, GameMode.FREE_FOR_ALL, GameMode.PRIVATE_ROOM) }
    var selectedMode by remember { mutableStateOf(GameMode.DUEL_1V1) }
    var maxPlayers by remember { mutableIntStateOf(2) }

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Host LAN Room",
                subtitle = if (localIp.isNotBlank()) "Device IP: $localIp" else "Connect Wi-Fi or Hotspot",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text("SELECT MODE", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                }
                items(modes) { mode ->
                    val selected = selectedMode == mode
                    GlassCard(
                        borderColor = if (selected) NeonCyan else GlassBorder,
                        onClick = {
                            selectedMode = mode
                            maxPlayers = mode.defaultMaxPlayers.coerceIn(2, 4)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label.uppercase(), style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = SteelSlate)
                            }
                            if (selected) {
                                StatusBadge(text = "SELECTED", color = NeonCyan)
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("MAX PLAYERS", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(2, 3, 4).forEach { count ->
                            val active = maxPlayers == count
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) NeonCyan.copy(alpha = 0.22f) else GlassBorder.copy(alpha = 0.14f),
                                border = BorderStroke(1.5.dp, if (active) NeonCyan else GlassBorder),
                                onClick = { maxPlayers = count },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("lan_max_players_$count")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$count PLAYERS",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) NeonCyan else IceWhite
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                NeonPrimaryButton(
                    text = "Open Offline Lobby",
                    onClick = { onLaunchHost(selectedMode, maxPlayers) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "lan_start_host_button"
                )
            }
        }
    }
}

@Composable
fun LanJoinScreen(
    discoveredRooms: List<DiscoveredLanRoom>,
    isConnecting: Boolean,
    errorMessage: String?,
    onJoinRoom: (roomCode: String, hostIp: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var roomCode by remember { mutableStateOf("") }
    var hostIp by remember { mutableStateOf("") }

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Join LAN Room",
                subtitle = "Nearby Wi-Fi / Hotspot Rooms",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    GlassCard(borderColor = NeonCyan.copy(alpha = 0.45f)) {
                        Text(
                            text = "ENTER ROOM CODE & HOST IP",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonCyan
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "You can also paste the shared invite like K7M9P2@192.168.43.1 directly into Room Code.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSlate
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = roomCode,
                            onValueChange = { raw ->
                                if (raw.contains("@")) {
                                    val parts = raw.split("@", limit = 2)
                                    roomCode = parts[0].uppercase().filter { it.isLetterOrDigit() }.take(8)
                                    hostIp = parts[1].trim()
                                } else {
                                    roomCode = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
                                }
                            },
                            label = { Text("Room Code (e.g. K7M9P2)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonCyan,
                                unfocusedBorderColor = GlassBorder,
                                focusedTextColor = IceWhite,
                                unfocusedTextColor = IceWhite,
                                focusedLabelColor = NeonCyan,
                                unfocusedLabelColor = SteelSlate
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lan_join_code_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = hostIp,
                            onValueChange = { hostIp = it.trim() },
                            label = { Text("Host IP (e.g. 192.168.43.1)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonCyan,
                                unfocusedBorderColor = GlassBorder,
                                focusedTextColor = IceWhite,
                                unfocusedTextColor = IceWhite,
                                focusedLabelColor = NeonCyan,
                                unfocusedLabelColor = SteelSlate
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lan_join_ip_input")
                        )
                        if (errorMessage != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                color = EliminationCrimson.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, EliminationCrimson.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EliminationCrimson,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        NeonPrimaryButton(
                            text = if (isConnecting) "Connecting..." else "Connect to Room",
                            enabled = !isConnecting,
                            onClick = { onJoinRoom(roomCode, hostIp) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "lan_connect_button"
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = AegisTeal,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "AUTO-DISCOVERED NEARBY ROOMS (${discoveredRooms.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = AegisTeal
                        )
                    }
                }

                if (discoveredRooms.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                text = "Scanning Wi-Fi / Hotspot for active hosts... Make sure both phones are on the same network, or enter the Room Code & Host IP above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SteelSlate
                            )
                        }
                    }
                } else {
                    items(discoveredRooms, key = { it.roomCode }) { room ->
                        GlassCard(
                            borderColor = AegisTeal.copy(alpha = 0.65f),
                            onClick = {
                                if (!isConnecting) {
                                    roomCode = room.roomCode
                                    hostIp = room.hostIp
                                    onJoinRoom(room.roomCode, room.hostIp)
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = room.roomCode,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = NeonCyan
                                        )
                                        StatusBadge(text = room.mode.label, color = ElectricBlue)
                                    }
                                    Text(
                                        text = "Host: ${room.hostCallsign} • ${room.hostIp} • ${room.playerCount}/${room.maxPlayers}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSlate,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusBadge(text = if (room.status == "WAITING") "JOIN" else room.status, color = AegisTeal)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LanLobbyScreen(
    room: LanRoomSnapshot?,
    localPlayerId: String,
    isHost: Boolean,
    errorMessage: String?,
    onToggleReady: () -> Unit,
    onStartMatch: () -> Unit,
    onLeave: () -> Unit,
    onToast: (String) -> Unit
) {
    BackHandler(onBack = onLeave)
    val context = LocalContext.current
    val inviteString = room?.let { "${it.roomCode}@${it.hostIp}" }.orEmpty()
    val me = room?.players?.firstOrNull { it.playerId == localPlayerId }

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Offline Lobby",
                subtitle = room?.let { "${it.mode.label} • LAN Sync" } ?: "Connecting...",
                onBack = onLeave
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    GlassCard(borderColor = NeonCyan) {
                        Text("SHARE THIS ROOM CODE", style = MaterialTheme.typography.labelMedium, color = SteelSlate)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = room?.roomCode ?: "------",
                                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                    color = NeonCyan
                                )
                                Text(
                                    text = "HOST IP: ${room?.hostIp ?: "..."}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AegisTeal
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        if (inviteString.isNotBlank()) {
                                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cb.setPrimaryClip(ClipData.newPlainText("Phantom Strike LAN Invite", inviteString))
                                            onToast("Copied $inviteString")
                                        }
                                    },
                                    modifier = Modifier.testTag("lan_copy_code_button")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy room code and IP", tint = NeonCyan)
                                }
                                IconButton(
                                    onClick = {
                                        if (inviteString.isNotBlank()) {
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(
                                                    Intent.EXTRA_TEXT,
                                                    "Join my Phantom Strike offline LAN room!\nRoom Code: ${room?.roomCode}\nHost IP: ${room?.hostIp}\nPaste invite: $inviteString"
                                                )
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share LAN Room Code"))
                                        }
                                    },
                                    modifier = Modifier.testTag("lan_share_code_button")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Share room code", tint = AegisTeal)
                                }
                            }
                        }
                        if (!room?.lastEventText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = room?.lastEventText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = HazardAmber
                            )
                        }
                    }
                }

                if (errorMessage != null) {
                    item {
                        GlassCard(borderColor = EliminationCrimson) {
                            Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = EliminationCrimson)
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Group, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                            Text(
                                text = "SQUAD (${room?.players?.size ?: 0}/${room?.maxPlayers ?: 4})",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                        }
                        StatusBadge(text = if (isHost) "HOSTING" else "CONNECTED", color = AegisTeal)
                    }
                }

                items(room?.players.orEmpty(), key = { it.playerId }) { player ->
                    GlassCard(
                        borderColor = when {
                            !player.connected -> EliminationCrimson.copy(alpha = 0.5f)
                            player.ready -> AegisTeal
                            else -> GlassBorder
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AvatarBadge(avatarKey = "phantom", size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = player.callsign + if (player.playerId == localPlayerId) " (You)" else "",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = IceWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (player.isHost) {
                                        StatusBadge(text = "HOST", color = HazardAmber)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (player.connected) Icons.Default.Wifi else Icons.Default.WifiOff,
                                        contentDescription = null,
                                        tint = if (player.connected) AegisTeal else EliminationCrimson,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (player.connected) "LAN Linked" else "Disconnected",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SteelSlate
                                    )
                                }
                            }
                            if (player.ready) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AegisTeal, modifier = Modifier.size(18.dp))
                                    Text("READY", style = MaterialTheme.typography.labelSmall, color = AegisTeal)
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.HourglassEmpty, contentDescription = null, tint = HazardAmber, modifier = Modifier.size(18.dp))
                                    Text("WAIT", style = MaterialTheme.typography.labelSmall, color = HazardAmber)
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeonOutlineButton(
                    text = if (me?.ready == true) "Set Not Ready" else "Mark Ready",
                    onClick = onToggleReady,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "lan_toggle_ready_button"
                )
                if (isHost) {
                    val connectedCount = room?.players?.count { it.connected } ?: 0
                    NeonPrimaryButton(
                        text = if (connectedCount >= 2) "Start LAN Battle" else "Start Battle (Wait for Friends or Test)",
                        icon = Icons.Default.PlayArrow,
                        onClick = onStartMatch,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "lan_start_match_button"
                    )
                }
            }
        }
    }
}
