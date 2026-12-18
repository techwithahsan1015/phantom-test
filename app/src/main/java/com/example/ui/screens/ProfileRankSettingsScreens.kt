package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AvatarOption
import com.example.data.GameMode
import com.example.data.LeaderboardEntry
import com.example.data.MatchRecord
import com.example.data.MatchResultSummary
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonPrimaryButton
import com.example.ui.components.StatMiniTile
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
fun MatchResultScreen(
    summary: MatchResultSummary?,
    onPlayAgain: () -> Unit,
    onReturnLobby: () -> Unit,
    onBackDashboard: () -> Unit
) {
    BackHandler(onBack = onBackDashboard)
    val won = summary?.result == "VICTORY"
    val accent = if (won) NeonCyan else EliminationCrimson

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(2.dp, accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = "Match Result",
                    tint = accent,
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = summary?.result ?: "COMPLETE",
                style = MaterialTheme.typography.displayLarge,
                color = accent
            )
            Text(
                text = "${summary?.mode?.label?.uppercase() ?: "BATTLE"} • ${summary?.durationSec ?: 0}s",
                style = MaterialTheme.typography.labelMedium,
                color = SteelSlate
            )
            if (summary != null && summary.newLevel > summary.previousLevel) {
                Spacer(modifier = Modifier.height(10.dp))
                StatusBadge(text = "LEVEL UP! LV ${summary.newLevel}", color = HazardAmber)
            }
            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMiniTile("Elims", "${summary?.eliminations ?: 0}", NeonCyan, Modifier.weight(1f))
                StatMiniTile("Accuracy", "${summary?.accuracyPct ?: 0}%", HazardAmber, Modifier.weight(1f))
                StatMiniTile("XP", "+${summary?.xpEarned ?: 0}", AegisTeal, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(16.dp))

            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = accent.copy(alpha = 0.4f)) {
                ResultMetricRow("Damage Dealt", "${summary?.damageDealt ?: 0} DMG")
                Spacer(modifier = Modifier.height(8.dp))
                ResultMetricRow("Shots Hit / Fired", "${summary?.shotsHit ?: 0} / ${summary?.shotsFired ?: 0}")
                Spacer(modifier = Modifier.height(8.dp))
                ResultMetricRow("Deaths", "${summary?.deaths ?: 0}")
                Spacer(modifier = Modifier.height(8.dp))
                ResultMetricRow(
                    "Sync Mode",
                    if (summary?.isMultiplayer == true) "Cloud Room ${summary.roomCode}" else "Local Practice / Synced Stats"
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            NeonPrimaryButton(
                text = "Play Again",
                onClick = onPlayAgain,
                icon = Icons.Default.Replay,
                modifier = Modifier.fillMaxWidth(),
                testTag = "result_play_again_button"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!summary?.roomCode.isNullOrBlank()) {
                    NeonOutlineButton(
                        text = "Lobby",
                        onClick = onReturnLobby,
                        modifier = Modifier.weight(1f),
                        testTag = "result_lobby_button"
                    )
                }
                NeonOutlineButton(
                    text = "Dashboard",
                    onClick = onBackDashboard,
                    icon = Icons.Default.Home,
                    accentColor = SteelSlate,
                    modifier = Modifier.weight(1f),
                    testTag = "result_dashboard_button"
                )
            }
        }
    }
}

@Composable
private fun ResultMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = SteelSlate)
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = IceWhite)
    }
}

@Composable
fun ProfileScreen(
    profile: UserProfile,
    historyState: UiState<List<MatchRecord>>,
    isBusy: Boolean,
    onSaveIdentity: (callsign: String, avatarKey: String) -> Unit
) {
    var callsign by remember(profile.callsign) { mutableStateOf(profile.callsign) }
    var selectedAvatar by remember(profile.avatarKey) { mutableStateOf(profile.avatarKey) }
    val achievements = remember(profile) { profile.achievements() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "OPERATOR PROFILE",
                style = MaterialTheme.typography.headlineLarge,
                color = IceWhite
            )
        }
        item {
            GlassCard(borderColor = NeonCyan.copy(alpha = 0.45f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarBadge(avatarKey = selectedAvatar, size = 68.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.callsign.uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = IceWhite
                        )
                        StatusBadge(text = "LEVEL ${profile.level} • ${profile.xp} XP", color = NeonCyan)
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { profile.xpProgressFraction },
                            color = NeonCyan,
                            trackColor = ElectricBlue.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = callsign,
                    onValueChange = { callsign = it.take(24) },
                    label = { Text("Callsign", color = SteelSlate) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = IceWhite,
                        unfocusedTextColor = IceWhite,
                        cursorColor = NeonCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_callsign_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = "SELECT AVATAR", style = MaterialTheme.typography.labelSmall, color = SteelSlate)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AvatarOption.entries.forEach { option ->
                        val active = selectedAvatar == option.key
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedAvatar = option.key }
                                .padding(6.dp)
                                .testTag("avatar_option_${option.key}")
                        ) {
                            AvatarBadge(
                                avatarKey = option.key,
                                size = 48.dp,
                                borderColor = if (active) NeonCyan else GlassBorder
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) NeonCyan else SteelSlate
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                NeonPrimaryButton(
                    text = if (isBusy) "Saving..." else "Save Profile",
                    onClick = { onSaveIdentity(callsign, selectedAvatar) },
                    icon = Icons.Default.Save,
                    enabled = !isBusy && callsign.trim().length >= 2,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "save_profile_button"
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMiniTile("Wins", "${profile.wins}", AegisTeal, Modifier.weight(1f))
                StatMiniTile("Losses", "${profile.losses}", EliminationCrimson, Modifier.weight(1f))
                StatMiniTile("Elims", "${profile.eliminations}", NeonCyan, Modifier.weight(1f))
                StatMiniTile("Acc", "${profile.accuracyPct}%", HazardAmber, Modifier.weight(1f))
            }
        }

        item {
            Text(
                text = "ACHIEVEMENTS",
                style = MaterialTheme.typography.titleMedium,
                color = NeonCyan
            )
        }
        items(achievements) { ach ->
            GlassCard(
                borderColor = if (ach.unlocked) HazardAmber.copy(alpha = 0.5f) else GlassBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.MilitaryTech,
                        contentDescription = null,
                        tint = if (ach.unlocked) HazardAmber else SteelSlate.copy(alpha = 0.45f),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ach.title.uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (ach.unlocked) IceWhite else SteelSlate
                        )
                        Text(
                            text = ach.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSlate
                        )
                    }
                    StatusBadge(
                        text = if (ach.unlocked) "UNLOCKED" else ach.progressLabel,
                        color = if (ach.unlocked) HazardAmber else SteelSlate
                    )
                }
            }
        }

        item {
            Text(
                text = "MATCH HISTORY",
                style = MaterialTheme.typography.titleMedium,
                color = NeonCyan
            )
        }
        when (historyState) {
            UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NeonCyan, modifier = Modifier.size(26.dp))
                }
            }
            is UiState.Error -> item {
                GlassCard(borderColor = EliminationCrimson.copy(alpha = 0.5f)) {
                    Text(historyState.message, color = EliminationCrimson, style = MaterialTheme.typography.bodySmall)
                }
            }
            is UiState.Success -> {
                if (historyState.data.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                text = "No battles recorded yet. Complete a Practice Mode drill or Multiplayer Match to log your combat record.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SteelSlate,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    items(historyState.data) { record ->
                        val isWin = record.result == "VICTORY"
                        GlassCard(
                            borderColor = (if (isWin) AegisTeal else EliminationCrimson).copy(alpha = 0.35f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = GameMode.fromId(record.mode).label.uppercase(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = IceWhite
                                    )
                                    Text(
                                        text = "${record.eliminations} elims • ${record.accuracyPct}% acc • ${record.durationSec}s",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSlate
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    StatusBadge(
                                        text = record.result,
                                        color = if (isWin) AegisTeal else EliminationCrimson
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "+${record.xpEarned} XP",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HazardAmber
                                    )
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
fun LeaderboardScreen(
    leaderboardState: UiState<List<LeaderboardEntry>>,
    currentUserId: String
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "GLOBAL LEADERBOARD",
                style = MaterialTheme.typography.headlineLarge,
                color = IceWhite
            )
            Text(
                text = "LIVE CLOUD STANDINGS BY XP",
                style = MaterialTheme.typography.labelSmall,
                color = NeonCyan
            )
        }

        when (leaderboardState) {
            UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NeonCyan)
                }
            }
            is UiState.Error -> item {
                GlassCard(borderColor = EliminationCrimson.copy(alpha = 0.5f)) {
                    Text(leaderboardState.message, color = EliminationCrimson, style = MaterialTheme.typography.bodyMedium)
                }
            }
            is UiState.Success -> {
                val entries = leaderboardState.data
                if (entries.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                text = "No ranked operators yet. Complete a battle to claim the #1 spot!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SteelSlate,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    itemsIndexed(entries, key = { _, e -> e.userId }) { idx, entry ->
                        val isMe = entry.userId == currentUserId
                        val rankColor = when (idx) {
                            0 -> HazardAmber
                            1 -> NeonCyan
                            2 -> ElectricBlue
                            else -> SteelSlate
                        }
                        GlassCard(
                            borderColor = if (isMe) NeonCyan else rankColor.copy(alpha = 0.35f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = rankColor,
                                    modifier = Modifier.width(42.dp)
                                )
                                AvatarBadge(avatarKey = entry.avatarKey, size = 44.dp, borderColor = rankColor)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = entry.callsign.uppercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = IceWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isMe) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            StatusBadge(text = "YOU", color = NeonCyan)
                                        }
                                    }
                                    Text(
                                        text = "LV ${entry.level} • ${entry.wins}W • ${entry.eliminations} elims • ${entry.accuracyPct}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSlate
                                    )
                                }
                                Text(
                                    text = "${entry.xp} XP",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = rankColor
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
fun SettingsScreen(
    profile: UserProfile,
    cameraGranted: Boolean,
    onSaveSettings: (soundEnabled: Boolean, hapticsEnabled: Boolean, overlayIntensity: Int) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var sound by remember(profile.soundEnabled) { mutableStateOf(profile.soundEnabled) }
    var haptics by remember(profile.hapticsEnabled) { mutableStateOf(profile.hapticsEnabled) }
    var intensity by remember(profile.arOverlayIntensity) { mutableFloatStateOf(profile.arOverlayIntensity.toFloat()) }

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Settings",
                subtitle = "Audio, AR & Privacy",
                onBack = onBack
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    GlassCard {
                        Text("COMBAT PREFERENCES", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                        Spacer(modifier = Modifier.height(12.dp))
                        SettingsToggleRow(
                            title = "Sound Effects",
                            subtitle = "Procedural pulse fire, hit confirm, reload audio",
                            checked = sound,
                            onCheckedChange = {
                                sound = it
                                onSaveSettings(sound, haptics, intensity.toInt())
                            },
                            testTag = "settings_sound_switch"
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        SettingsToggleRow(
                            title = "Haptic Feedback",
                            subtitle = "Vibration pulses on shot and confirmed hits",
                            checked = haptics,
                            onCheckedChange = {
                                haptics = it
                                onSaveSettings(sound, haptics, intensity.toInt())
                            },
                            testTag = "settings_haptics_switch"
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("AR Overlay Intensity", style = MaterialTheme.typography.bodyMedium, color = IceWhite)
                            Text("${intensity.toInt()}%", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                        }
                        Slider(
                            value = intensity,
                            onValueChange = { intensity = it },
                            onValueChangeFinished = { onSaveSettings(sound, haptics, intensity.toInt()) },
                            valueRange = 20f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = NeonCyan,
                                activeTrackColor = NeonCyan,
                                inactiveTrackColor = ElectricBlue.copy(alpha = 0.25f)
                            )
                        )
                    }
                }

                item {
                    GlassCard(borderColor = AegisTeal.copy(alpha = 0.4f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, null, tint = AegisTeal, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("PRIVACY & ARCHITECTURE", style = MaterialTheme.typography.titleMedium, color = AegisTeal)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        ResultMetricRow("Camera Status", if (cameraGranted) "Granted (Foreground Only)" else "Simulated Grid Fallback")
                        Spacer(modifier = Modifier.height(6.dp))
                        ResultMetricRow("Location Tracking", "Disabled")
                        Spacer(modifier = Modifier.height(6.dp))
                        ResultMetricRow("AR Spatial Engine", "Modular Simulated Anchor")
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Simulated virtual projectiles only. Designed for future native Unity AR Foundation / Google ARCore Cloud Anchors and Cloud Functions authoritative hit validation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSlate
                        )
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EliminationCrimson.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, EliminationCrimson.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onSignOut)
                            .testTag("sign_out_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, null, tint = EliminationCrimson, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("SIGN OUT", style = MaterialTheme.typography.labelLarge, color = EliminationCrimson)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = IceWhite)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = SteelSlate)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = IceWhite,
                checkedTrackColor = NeonCyan.copy(alpha = 0.7f),
                uncheckedThumbColor = SteelSlate,
                uncheckedTrackColor = GlassBorder
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
