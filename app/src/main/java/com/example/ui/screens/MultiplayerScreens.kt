package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BattleRoom
import com.example.data.GameMode
import com.example.data.RoomPlayer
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
fun CreateRoomScreen(
    isBusy: Boolean,
    onCreate: (GameMode, Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val multiplayerModes = remember { GameMode.entries.filter { it.isMultiplayer } }
    var selectedMode by remember { mutableStateOf(GameMode.DUEL_1V1) }
    var maxPlayers by remember { mutableIntStateOf(selectedMode.defaultMaxPlayers) }

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Create Battle",
                subtitle = "Private Multiplayer Room",
                onBack = onBack
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = "SELECT GAME MODE",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )
                }
                items(multiplayerModes) { mode ->
                    val selected = selectedMode == mode
                    GlassCard(
                        borderColor = if (selected) NeonCyan else GlassBorder,
                        onClick = {
                            selectedMode = mode
                            maxPlayers = mode.defaultMaxPlayers
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("select_mode_${mode.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label.uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) NeonCyan else IceWhite
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSlate
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = NeonCyan
                                )
                            }
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "MAX OPERATORS",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(2, 3, 4).forEach { count ->
                            val active = maxPlayers == count
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) NeonCyan.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.2.dp, if (active) NeonCyan else GlassBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { maxPlayers = count }
                                    .testTag("max_players_$count")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$count PLAYERS",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) NeonCyan else SteelSlate
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    GlassCard(borderColor = ElectricBlue.copy(alpha = 0.45f)) {
                        Text(
                            text = "CLOUD SYNC NOTICE",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricBlue
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Generates a unique 6-character Room ID backed by Cloud Firestore. Share it with squadmates to join your private lobby.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSlate
                        )
                    }
                }
            }
            Box(modifier = Modifier.padding(16.dp)) {
                NeonPrimaryButton(
                    text = if (isBusy) "Creating Room..." else "Generate Room ID",
                    onClick = { onCreate(selectedMode, maxPlayers) },
                    icon = Icons.Default.AddCircle,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "confirm_create_room_button"
                )
            }
        }
    }
}

@Composable
fun JoinRoomScreen(
    isBusy: Boolean,
    activeRooms: List<BattleRoom>,
    onJoin: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var roomCode by remember { mutableStateOf("") }

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Join Battle",
                subtitle = "Connect via Room Code",
                onBack = onBack
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    GlassCard(borderColor = NeonCyan.copy(alpha = 0.45f)) {
                        Text(
                            text = "ENTER ROOM ID",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonCyan
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = roomCode,
                            onValueChange = { input ->
                                roomCode = input.uppercase().filter { it.isLetterOrDigit() }.take(8)
                            },
                            placeholder = { Text("e.g. PS7K2M", color = SteelSlate.copy(alpha = 0.6f)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonCyan,
                                unfocusedBorderColor = GlassBorder,
                                focusedTextColor = IceWhite,
                                unfocusedTextColor = IceWhite,
                                cursorColor = NeonCyan
                            ),
                            textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("room_code_input")
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        NeonPrimaryButton(
                            text = if (isBusy) "Connecting..." else "Join Squad Room",
                            onClick = { onJoin(roomCode) },
                            icon = Icons.Default.Group,
                            enabled = !isBusy && roomCode.length >= 4,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "join_room_submit_button"
                        )
                    }
                }
                item {
                    Text(
                        text = "YOUR RECENT ROOMS",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )
                }
                if (activeRooms.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                text = "No active rooms joined yet. Enter a friend's Room ID above or create a new battle from the Dashboard.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SteelSlate,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    items(activeRooms) { room ->
                        GlassCard(
                            borderColor = AegisTeal.copy(alpha = 0.35f),
                            onClick = { onJoin(room.roomCode) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = room.roomCode,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = IceWhite
                                    )
                                    Text(
                                        text = "${GameMode.fromId(room.mode).label} • ${room.memberUids.size}/${room.maxPlayers} operators",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSlate
                                    )
                                }
                                StatusBadge(text = room.status, color = AegisTeal)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LobbyScreen(
    room: BattleRoom?,
    players: List<RoomPlayer>,
    currentUserId: String,
    isCalibrated: Boolean,
    onCopyCode: (String) -> Unit,
    onToggleReady: () -> Unit,
    onCalibrate: () -> Unit,
    onStartMatch: () -> Unit,
    onLeave: () -> Unit
) {
    BackHandler(onBack = onLeave)
    val context = LocalContext.current
    val isHost = room?.hostUid == currentUserId
    val me = players.firstOrNull { it.userId == currentUserId }
    val amReady = me?.ready == true
    val allReady = players.isNotEmpty() && players.all { it.ready }
    val mode = GameMode.fromId(room?.mode)

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Battle Lobby",
                subtitle = mode.label,
                onBack = onLeave,
                trailing = {
                    StatusBadge(
                        text = if (room != null) "ONLINE" else "SYNCING",
                        color = if (room != null) AegisTeal else HazardAmber,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Room Code Card
                item {
                    GlassCard(borderColor = NeonCyan.copy(alpha = 0.6f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "ROOM ACCESS CODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelSlate
                                )
                                Text(
                                    text = room?.roomCode ?: "------",
                                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                    color = NeonCyan
                                )
                            }
                            IconButton(
                                onClick = {
                                    val code = room?.roomCode ?: return@IconButton
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Room ID", code))
                                    onCopyCode(code)
                                },
                                modifier = Modifier.testTag("copy_room_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy Room ID",
                                    tint = NeonCyan
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(text = "${players.size}/${room?.maxPlayers ?: 4} OPERATORS", color = ElectricBlue)
                            StatusBadge(
                                text = if (isCalibrated || room?.arenaCalibrated == true) "CALIBRATED" else "ANCHOR PENDING",
                                color = if (isCalibrated || room?.arenaCalibrated == true) AegisTeal else HazardAmber
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "SQUAD ROSTER",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )
                }

                items(players, key = { it.userId }) { player ->
                    val playerIsHost = player.userId == room?.hostUid
                    GlassCard(
                        borderColor = if (player.ready) AegisTeal.copy(alpha = 0.55f) else GlassBorder
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarBadge(avatarKey = player.avatarKey, size = 48.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = player.callsign.uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = IceWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (playerIsHost) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        StatusBadge(text = "HOST", color = HazardAmber)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (player.connected) Icons.Default.Wifi else Icons.Default.WifiOff,
                                        contentDescription = null,
                                        tint = if (player.connected) AegisTeal else EliminationCrimson,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (player.connected) "Connected • ${player.hp} HP" else "Disconnected",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSlate
                                    )
                                }
                            }
                            StatusBadge(
                                text = if (player.ready) "READY" else "WAIT",
                                color = if (player.ready) AegisTeal else HazardAmber
                            )
                        }
                    }
                }

                // Empty slot placeholders
                val maxSlots = (room?.maxPlayers ?: 2L).toInt()
                val emptyCount = (maxSlots - players.size).coerceAtLeast(0)
                items(emptyCount) { idx ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, GlassBorder.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.4f))
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, SteelSlate.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HourglassEmpty,
                                    contentDescription = null,
                                    tint = SteelSlate.copy(alpha = 0.5f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "OPEN SLOT ${players.size + idx + 1} • SHARE CODE",
                                style = MaterialTheme.typography.labelMedium,
                                color = SteelSlate.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeonOutlineButton(
                        text = "Calibrate",
                        onClick = onCalibrate,
                        icon = Icons.Default.QrCodeScanner,
                        modifier = Modifier.weight(1f),
                        testTag = "lobby_calibrate_button"
                    )
                    NeonOutlineButton(
                        text = if (amReady) "Not Ready" else "Ready Up",
                        onClick = onToggleReady,
                        accentColor = if (amReady) HazardAmber else AegisTeal,
                        modifier = Modifier.weight(1f),
                        testTag = "lobby_ready_button"
                    )
                }
                NeonPrimaryButton(
                    text = when {
                        players.size == 1 -> "Start Solo Sim Battle"
                        isHost && allReady -> "Deploy AR Battle"
                        isHost -> "Force Start Match"
                        else -> "Waiting for Host"
                    },
                    onClick = onStartMatch,
                    icon = Icons.Default.PlayArrow,
                    enabled = isHost || players.size == 1 || room?.status == "ACTIVE",
                    containerColor = if (allReady || players.size == 1) NeonCyan else ElectricBlue,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "lobby_start_match_button"
                )
            }
        }
    }
}
