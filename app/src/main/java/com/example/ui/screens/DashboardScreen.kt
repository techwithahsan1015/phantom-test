package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BattleRoom
import com.example.data.GameMode
import com.example.data.UserProfile
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonPrimaryButton
import com.example.ui.components.StatMiniTile
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AbyssVoid
import com.example.ui.theme.AegisTeal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SteelSlate

@Composable
fun DashboardScreen(
    profile: UserProfile,
    activeRooms: List<BattleRoom>,
    onPlayNow: () -> Unit,
    onPracticeMode: () -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectMode: (GameMode) -> Unit,
    onResumeRoom: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Operator Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenProfile)
                        .testTag("dashboard_avatar_button")
                ) {
                    AvatarBadge(avatarKey = profile.avatarKey, size = 56.dp)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profile.callsign.uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusBadge(text = "LV ${profile.level}", color = NeonCyan)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { profile.xpProgressFraction },
                        color = NeonCyan,
                        trackColor = ElectricBlue.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${profile.xpIntoLevel} / 500 XP TO LEVEL ${profile.level + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelSlate
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("dashboard_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = NeonCyan
                    )
                }
            }
        }

        // Hero Arena Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(BorderStroke(1.2.dp, NeonCyan.copy(alpha = 0.45f)), RoundedCornerShape(20.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_arena),
                    contentDescription = "Phantom Strike AR Battlefield",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    AbyssVoid.copy(alpha = 0.25f),
                                    AbyssVoid.copy(alpha = 0.55f),
                                    AbyssVoid.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(text = "SEASON 01 • LIVE", color = AegisTeal)
                        StatusBadge(text = "AR SIMULATOR", color = NeonCyan)
                    }
                    Column {
                        Text(
                            text = "PHANTOM STRIKE",
                            style = MaterialTheme.typography.displayMedium,
                            color = IceWhite
                        )
                        Text(
                            text = "Virtual targets • 20 DMG hits • 100 HP / 50 SHD",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSlate
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        NeonPrimaryButton(
                            text = "Play Now",
                            onClick = onPlayNow,
                            icon = Icons.Default.PlayArrow,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "play_now_button"
                        )
                    }
                }
            }
        }

        // Core Stats Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMiniTile(
                    label = "Wins",
                    value = profile.wins.toString(),
                    accent = AegisTeal,
                    modifier = Modifier.weight(1f)
                )
                StatMiniTile(
                    label = "Elims",
                    value = profile.eliminations.toString(),
                    accent = NeonCyan,
                    modifier = Modifier.weight(1f)
                )
                StatMiniTile(
                    label = "Accuracy",
                    value = "${profile.accuracyPct}%",
                    accent = HazardAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Deploy Grid
        item {
            Text(
                text = "COMMAND ACTIONS",
                style = MaterialTheme.typography.titleMedium,
                color = NeonCyan
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ActionTile(
                    title = "Create Battle",
                    subtitle = "Host 2–4 player room",
                    icon = Icons.Default.AddCircle,
                    accent = NeonCyan,
                    onClick = onCreateRoom,
                    testTag = "create_battle_button",
                    modifier = Modifier.weight(1f)
                )
                ActionTile(
                    title = "Join Battle",
                    subtitle = "Enter Room ID",
                    icon = Icons.Default.GroupAdd,
                    accent = ElectricBlue,
                    onClick = onJoinRoom,
                    testTag = "join_battle_button",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ActionTile(
                    title = "Practice Mode",
                    subtitle = "AR target drills",
                    icon = Icons.Default.TrackChanges,
                    accent = AegisTeal,
                    onClick = onPracticeMode,
                    testTag = "practice_mode_button",
                    modifier = Modifier.weight(1f)
                )
                ActionTile(
                    title = "Leaderboard",
                    subtitle = "Global top ranks",
                    icon = Icons.Default.EmojiEvents,
                    accent = HazardAmber,
                    onClick = onOpenLeaderboard,
                    testTag = "dashboard_leaderboard_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Active Rooms resume strip if any exist
        if (activeRooms.isNotEmpty()) {
            item {
                Text(
                    text = "ACTIVE SQUAD ROOMS",
                    style = MaterialTheme.typography.titleMedium,
                    color = AegisTeal
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeRooms.take(2).forEach { room ->
                        GlassCard(
                            borderColor = AegisTeal.copy(alpha = 0.4f),
                            onClick = { onResumeRoom(room.roomCode) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("resume_room_${room.roomCode}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "ROOM ${room.roomCode}",
                                        style = MaterialTheme.typography.titleLarge,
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

        // Game Modes Carousel Cards
        item {
            Text(
                text = "BATTLE MODES",
                style = MaterialTheme.typography.titleMedium,
                color = NeonCyan
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GameMode.entries.forEach { mode ->
                    GlassCard(
                        borderColor = if (mode == GameMode.PRACTICE) AegisTeal.copy(alpha = 0.4f) else GlassBorder,
                        onClick = { onSelectMode(mode) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mode_card_${mode.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        (if (mode.isMultiplayer) ElectricBlue else AegisTeal).copy(alpha = 0.2f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (mode.isMultiplayer) Icons.Default.MyLocation else Icons.Default.TrackChanges,
                                    contentDescription = null,
                                    tint = if (mode.isMultiplayer) NeonCyan else AegisTeal
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label.uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = IceWhite
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSlate,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusBadge(
                                text = if (mode.isMultiplayer) "2–${mode.defaultMaxPlayers}P" else "SOLO",
                                color = if (mode.isMultiplayer) NeonCyan else AegisTeal
                            )
                        }
                    }
                }
            }
        }

        // Arena Calibration shortcut
        item {
            GlassCard(
                borderColor = NeonCyan.copy(alpha = 0.35f),
                onClick = onOpenCalibration,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calibrate_arena_shortcut")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AR ARENA CALIBRATION",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                        Text(
                            text = "Align QR anchor marker or manual FOV offset",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSlate
                        )
                    }
                    StatusBadge(text = "SETUP", color = NeonCyan)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = IceWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SteelSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
