package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.GameMode
import com.example.data.MatchResultSummary
import com.example.game.ArBattleEngine
import com.example.game.BattleAudioEngine
import com.example.game.BattleFeedBanner
import com.example.game.BattleHudState
import com.example.game.ProjectileTracer
import com.example.game.SimulatedArenaAnchor
import com.example.game.VirtualTarget
import com.example.game.WeaponType
import com.example.game.WorldHitResult
import com.example.game.WorldHitZone
import com.example.lan.LanMultiplayerEngine
import com.example.lan.LanNetworkUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private enum class OfflineStep {
    HUB,
    LAN_HOST_SETUP,
    LAN_JOIN,
    LAN_LOBBY,
    CAMERA_PERMISSION,
    CALIBRATION,
    BATTLE,
    RESULT
}

/**
 * Self-contained offline arena powering both:
 * 1) Solo AR Practice (vs bot drones)
 * 2) Mini Militia-style Offline LAN Multiplayer (Wi-Fi / Mobile Hotspot, Room Code + IP,
 *    auto-discovery, real-time TCP socket sync, and host-authoritative 20-damage validation).
 */
@Composable
fun OfflinePracticeShell(onExitOffline: () -> Unit) {
    val context = LocalContext.current
    val audioEngine = remember { BattleAudioEngine() }
    val lanEngine = remember(context) { LanMultiplayerEngine(context) }

    val lanRoom by lanEngine.roomState.collectAsState()
    val discoveredRooms by lanEngine.discoveredRooms.collectAsState()
    val isHost by lanEngine.isHost.collectAsState()
    val isConnecting by lanEngine.connecting.collectAsState()
    val lanError by lanEngine.statusError.collectAsState()
    val damageNotice by lanEngine.damageNotice.collectAsState()

    var callsign by rememberSaveable { mutableStateOf("Operator_${lanEngine.localPlayerId.takeLast(3).uppercase()}") }
    var step by rememberSaveable { mutableStateOf(OfflineStep.HUB) }
    var isLanMatch by rememberSaveable { mutableStateOf(false) }
    var cameraGranted by rememberSaveable { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(SimulatedArenaAnchor()) }
    var hud by remember { mutableStateOf(BattleHudState(mode = GameMode.PRACTICE)) }
    var lastResult by remember { mutableStateOf<MatchResultSummary?>(null) }

    var lastShotTimeMs by remember { mutableLongStateOf(0L) }
    var reloadStartMs by remember { mutableLongStateOf(0L) }
    var matchStartMs by remember { mutableLongStateOf(0L) }
    var tracerSeq by remember { mutableLongStateOf(0L) }
    var bannerSeq by remember { mutableLongStateOf(0L) }
    var battleRunId by remember { mutableIntStateOf(0) }
    var lastSeenMatchSeq by remember { mutableIntStateOf(0) }
    val weaponMagAmmo = remember {
        mutableMapOf<WeaponType, Int>().apply {
            WeaponType.entries.forEach { put(it, it.maxAmmo) }
        }
    }

    DisposableEffect(Unit) {
        onDispose { lanEngine.stopAll() }
    }

    // Start/stop UDP room discovery only while on the Join LAN screen
    LaunchedEffect(step) {
        if (step == OfflineStep.LAN_JOIN) {
            lanEngine.startDiscovery()
        } else {
            lanEngine.stopDiscovery()
        }
    }

    fun finishMatch(winnerLabel: String) {
        if (hud.matchFinished) return
        val duration = ((System.currentTimeMillis() - matchStartMs) / 1000L).coerceAtLeast(1L).toInt()
        val room = lanRoom
        val me = room?.players?.firstOrNull { it.playerId == lanEngine.localPlayerId }
        val mode = if (isLanMatch && room != null) room.mode else GameMode.PRACTICE
        val elims = if (isLanMatch && me != null) me.eliminations else hud.eliminations
        val deaths = if (isLanMatch && me != null) me.deaths else hud.deaths
        val summary = MatchResultSummary(
            mode = mode,
            roomCode = if (isLanMatch) room?.roomCode.orEmpty() else "",
            result = winnerLabel,
            eliminations = elims,
            deaths = deaths,
            shotsFired = hud.shotsFired,
            shotsHit = hud.shotsHit,
            damageDealt = hud.damageDealt,
            durationSec = duration,
            xpEarned = if (winnerLabel == "VICTORY") 150 + elims * 30 else 50 + elims * 15,
            previousLevel = 1,
            newLevel = 1,
            isMultiplayer = isLanMatch
        )
        hud = hud.copy(
            matchFinished = true,
            winnerLabel = winnerLabel,
            elapsedSec = duration,
            eliminations = elims,
            deaths = deaths
        )
        lastResult = summary
    }

    fun startBattleNow() {
        val now = System.currentTimeMillis()
        matchStartMs = now
        lastShotTimeMs = 0L
        reloadStartMs = 0L
        lastResult = null
        val room = lanRoom
        val remotePlayers = if (isLanMatch && room != null) {
            val ids = room.players.map { it.playerId }
            room.players
                .filter { it.playerId != lanEngine.localPlayerId && it.connected }
                .map { it.toRoomPlayer(room.roomCode, ids) }
        } else {
            emptyList()
        }
        val initialTargets = if (isLanMatch && remotePlayers.isNotEmpty()) {
            ArBattleEngine.syncRemotePlayers(emptyList(), remotePlayers, lanEngine.localPlayerId)
        } else {
            ArBattleEngine.spawnPracticeTargets(3)
        }

        WeaponType.entries.forEach { weaponMagAmmo[it] = it.maxAmmo }
        val startWeapon = hud.selectedWeapon
        hud = BattleHudState(
            mode = if (isLanMatch && room != null) room.mode else GameMode.PRACTICE,
            roomCode = if (isLanMatch) room?.roomCode.orEmpty() else "",
            playerHp = VirtualTarget.MAX_HP,
            playerShield = VirtualTarget.MAX_SHIELD,
            selectedWeapon = startWeapon,
            ammo = startWeapon.maxAmmo,
            maxAmmo = startWeapon.maxAmmo,
            targets = initialTargets,
            targetGoal = if (isLanMatch && remotePlayers.isNotEmpty()) remotePlayers.size else 5,
            cameraActive = cameraGranted,
            anchorLabel = anchor.anchorModeLabel
        )
        battleRunId++
        step = OfflineStep.BATTLE
    }

    fun selectWeapon(weapon: WeaponType) {
        val current = hud
        if (current.selectedWeapon == weapon) return
        weaponMagAmmo[current.selectedWeapon] = current.ammo
        val restoredAmmo = (weaponMagAmmo[weapon] ?: weapon.maxAmmo).coerceIn(0, weapon.maxAmmo)
        audioEngine.playReload()
        hud = current.copy(
            selectedWeapon = weapon,
            ammo = restoredAmmo,
            maxAmmo = weapon.maxAmmo,
            reloading = false,
            reloadProgress = 0f,
            cooldownFraction = 0f,
            feedBanner = BattleFeedBanner(
                id = ++bannerSeq,
                text = "${weapon.displayName} [${weapon.rangeTag}]",
                isCritical = false,
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    // React to incoming LAN match transitions (host starting match, returning to lobby, winner declared)
    LaunchedEffect(lanRoom?.status, lanRoom?.matchSeq, isLanMatch) {
        val room = lanRoom ?: return@LaunchedEffect
        if (!isLanMatch) return@LaunchedEffect
        when (room.status) {
            "PLAYING" -> {
                if (room.matchSeq > lastSeenMatchSeq && step == OfflineStep.LAN_LOBBY) {
                    lastSeenMatchSeq = room.matchSeq
                    step = OfflineStep.CAMERA_PERMISSION
                }
            }
            "FINISHED" -> {
                if (step == OfflineStep.BATTLE && !hud.matchFinished) {
                    val didWin = room.winnerId == lanEngine.localPlayerId
                    finishMatch(if (didWin) "VICTORY" else "DEFEAT")
                }
            }
            "WAITING" -> {
                if (step == OfflineStep.RESULT) {
                    step = OfflineStep.LAN_LOBBY
                }
            }
        }
    }

    // Flash red damage vignette + play hit sound when a friend hits us over LAN
    LaunchedEffect(damageNotice?.seq) {
        val notice = damageNotice ?: return@LaunchedEffect
        audioEngine.playDamageTaken()
        val now = System.currentTimeMillis()
        hud = hud.copy(
            damageFlashAlpha = 1f,
            feedBanner = BattleFeedBanner(
                id = ++bannerSeq,
                text = when {
                    notice.eliminated && notice.isHeadshot -> "HEADSHOT ELIM BY ${notice.fromCallsign} (-${notice.damage})"
                    notice.eliminated -> "ELIMINATED BY ${notice.fromCallsign}"
                    notice.isHeadshot -> "HEADSHOT! -${notice.damage} BY ${notice.fromCallsign}"
                    else -> "HIT -${notice.damage} BY ${notice.fromCallsign}"
                },
                isCritical = true,
                createdAtMs = now
            )
        )
        lanEngine.clearDamageNotice()
    }

    // Keep LAN player HP/Shield/targets synced in real time during battle
    LaunchedEffect(lanRoom?.players, step) {
        val room = lanRoom ?: return@LaunchedEffect
        if (!isLanMatch || step != OfflineStep.BATTLE) return@LaunchedEffect
        val me = room.players.firstOrNull { it.playerId == lanEngine.localPlayerId }
        val ids = room.players.map { it.playerId }
        val remotePlayers = room.players
            .filter { it.playerId != lanEngine.localPlayerId && it.connected }
            .map { it.toRoomPlayer(room.roomCode, ids) }
        hud = hud.copy(
            playerHp = me?.hp ?: hud.playerHp,
            playerShield = me?.shield ?: hud.playerShield,
            eliminations = me?.eliminations ?: hud.eliminations,
            deaths = me?.deaths ?: hud.deaths,
            targets = if (remotePlayers.isNotEmpty()) {
                ArBattleEngine.syncRemotePlayers(hud.targets, remotePlayers, lanEngine.localPlayerId)
            } else {
                hud.targets
            }
        )
    }

    fun fireAt(normX: Float, normY: Float): Boolean {
        val current = hud
        if (current.matchFinished) return false
        val now = System.currentTimeMillis()
        if (current.reloading) return false
        if (now - lastShotTimeMs < current.selectedWeapon.cooldownMs) return false
        if (current.ammo <= 0) {
            audioEngine.playEmptyClick()
            reloadStartMs = now
            audioEngine.playReload()
            hud = current.copy(reloading = true, reloadProgress = 0f)
            return false
        }

        lastShotTimeMs = now
        val hitResult = ArBattleEngine.findTargetHit(
            targets = current.targets,
            reticleX = normX,
            reticleY = normY,
            aimDownSights = current.aimDownSights
        )
        val hitTarget = hitResult?.target
        val tracer = ProjectileTracer(
            id = ++tracerSeq,
            targetNormX = normX,
            targetNormY = normY,
            hit = hitTarget != null,
            createdAtMs = now
        )
        val updatedTracers = (current.tracers + tracer).takeLast(10)

        audioEngine.playLaserShot()

        if (hitResult == null || hitTarget == null) {
            hud = current.copy(
                ammo = current.ammo - 1,
                shotsFired = current.shotsFired + 1,
                cooldownFraction = 1f,
                tracers = updatedTracers
            )
            return false
        }

        val damage = hitResult.damage
        val isHeadshot = hitResult.isHeadshot
        val (newHp, newShield) = ArBattleEngine.applyDamage(
            hp = hitTarget.hp,
            shield = hitTarget.shield,
            damage = damage
        )
        val eliminated = newHp <= 0
        if (eliminated || isHeadshot) {
            audioEngine.playElimination()
        } else {
            audioEngine.playHitConfirm()
        }

        if (isLanMatch && hitTarget.isRemotePlayer) {
            // Send authoritative HIT (HEADSHOT 50 vs BODY 20) over LAN socket to the host
            lanEngine.reportHit(hitTarget.id, isHeadshot = isHeadshot)
        }

        val newTargets = current.targets.map { t ->
            if (t.id == hitTarget.id) {
                t.copy(
                    hp = newHp,
                    shield = newShield,
                    lastHitAtMs = now,
                    eliminated = eliminated,
                    respawnAtMs = if (!t.isRemotePlayer && eliminated) now + 2200L else 0L
                )
            } else {
                t
            }
        }
        val newElims = current.eliminations + if (eliminated) 1 else 0
        val banner = BattleFeedBanner(
            id = ++bannerSeq,
            text = when {
                eliminated && isHeadshot -> "HEADSHOT! ${hitTarget.callsign} ELIMINATED"
                eliminated -> "${hitTarget.callsign} ELIMINATED"
                isHeadshot -> "HEADSHOT -$damage (${hitTarget.callsign})"
                else -> "BODY HIT -$damage (${hitTarget.callsign})"
            },
            isCritical = eliminated || isHeadshot,
            createdAtMs = now
        )
        hud = current.copy(
            ammo = current.ammo - 1,
            shotsFired = current.shotsFired + 1,
            shotsHit = current.shotsHit + 1,
            damageDealt = current.damageDealt + damage,
            eliminations = newElims,
            targets = newTargets,
            tracers = updatedTracers,
            cooldownFraction = 1f,
            hitMarkerAlpha = 1f,
            hitMarkerWasElimination = eliminated || isHeadshot,
            feedBanner = banner
        )
        if (!isLanMatch && newElims >= current.targetGoal) {
            finishMatch("VICTORY")
        }
        return true
    }

    fun handleWorldObjectHit(normX: Float, normY: Float, hit: WorldHitResult) {
        val current = hud
        val now = System.currentTimeMillis()
        if (current.matchFinished || current.reloading || current.ammo <= 0) return
        if (now - lastShotTimeMs < current.selectedWeapon.cooldownMs) return
        lastShotTimeMs = now

        val isHead = hit.zone == WorldHitZone.HEAD
        val damage = hit.zone.damage
        val tracer = ProjectileTracer(
            id = ++tracerSeq,
            targetNormX = normX,
            targetNormY = normY,
            hit = true,
            createdAtMs = now
        )
        audioEngine.playLaserShot()
        if (isHead) audioEngine.playElimination() else audioEngine.playHitConfirm()

        // In LAN mode, hitting a verified real-world human body sends exact headshot (50) / body (20) damage
        if (isLanMatch) {
            val activeRemote = current.targets.firstOrNull { it.isRemotePlayer && !it.eliminated }
            if (activeRemote != null) {
                lanEngine.reportHit(activeRemote.id, isHeadshot = isHead)
            }
        }
        hud = current.copy(
            ammo = (current.ammo - 1).coerceAtLeast(0),
            shotsFired = current.shotsFired + 1,
            shotsHit = current.shotsHit + 1,
            damageDealt = current.damageDealt + damage,
            cooldownFraction = 1f,
            tracers = (current.tracers + tracer).takeLast(10),
            hitMarkerAlpha = 1f,
            hitMarkerWasElimination = isHead,
            feedBanner = BattleFeedBanner(
                id = ++bannerSeq,
                text = if (isHead) {
                    "HEADSHOT -$damage (PLAYER)"
                } else {
                    "BODY HIT -$damage (PLAYER)"
                },
                isCritical = isHead,
                createdAtMs = now
            )
        )
    }

    fun consumeAmmoOnMiss(normX: Float, normY: Float) {
        val current = hud
        val now = System.currentTimeMillis()
        if (current.matchFinished || current.reloading) return
        if (now - lastShotTimeMs < current.selectedWeapon.cooldownMs) return
        if (current.ammo <= 0) {
            audioEngine.playEmptyClick()
            reloadStartMs = now
            audioEngine.playReload()
            hud = current.copy(reloading = true, reloadProgress = 0f)
            return
        }
        lastShotTimeMs = now
        val tracer = ProjectileTracer(
            id = ++tracerSeq,
            targetNormX = normX,
            targetNormY = normY,
            hit = false,
            createdAtMs = now
        )
        audioEngine.playLaserShot()
        hud = current.copy(
            ammo = current.ammo - 1,
            shotsFired = current.shotsFired + 1,
            cooldownFraction = 1f,
            tracers = (current.tracers + tracer).takeLast(10)
        )
    }

    // 50ms animation/game loop for target motion, tracers, cooldown, reload, and hit markers
    LaunchedEffect(step, battleRunId) {
        if (step != OfflineStep.BATTLE) return@LaunchedEffect
        var lastTick = System.currentTimeMillis()
        while (isActive && !hud.matchFinished) {
            delay(50L)
            val now = System.currentTimeMillis()
            val dtSec = ((now - lastTick).coerceIn(1L, 120L)) / 1000f
            lastTick = now

            hud = hud.let { s ->
                val movedTargets = ArBattleEngine.stepTargets(s.targets, dtSec, now, s.aimDownSights)
                val activeTracers = s.tracers.filter { now - it.createdAtMs < 260L }
                val cooldown = (1f - (now - lastShotTimeMs).toFloat() / s.selectedWeapon.cooldownMs)
                    .coerceIn(0f, 1f)
                val reloadProg = if (s.reloading) {
                    ((now - reloadStartMs).toFloat() / s.selectedWeapon.reloadMs).coerceIn(0f, 1f)
                } else 0f
                val finishReload = s.reloading && reloadProg >= 1f
                if (finishReload) {
                    weaponMagAmmo[s.selectedWeapon] = s.maxAmmo
                }
                val banner = s.feedBanner?.takeIf { now - it.createdAtMs < 1300L }

                s.copy(
                    targets = movedTargets,
                    tracers = activeTracers,
                    cooldownFraction = cooldown,
                    reloading = s.reloading && !finishReload,
                    reloadProgress = if (finishReload) 0f else reloadProg,
                    ammo = if (finishReload) s.maxAmmo else s.ammo,
                    hitMarkerAlpha = (s.hitMarkerAlpha - dtSec * 3.8f).coerceIn(0f, 1f),
                    damageFlashAlpha = (s.damageFlashAlpha - dtSec * 2.5f).coerceIn(0f, 1f),
                    feedBanner = banner,
                    elapsedSec = ((now - matchStartMs) / 1000L).coerceAtLeast(0L).toInt()
                )
            }
        }
    }

    BackHandler(enabled = step == OfflineStep.HUB, onBack = onExitOffline)

    when (step) {
        OfflineStep.HUB -> OfflineHubScreen(
            callsign = callsign,
            onCallsignChange = { callsign = it },
            onSoloPractice = {
                isLanMatch = false
                step = OfflineStep.CAMERA_PERMISSION
            },
            onHostLanRoom = {
                lanEngine.clearError()
                isLanMatch = true
                step = OfflineStep.LAN_HOST_SETUP
            },
            onJoinLanRoom = {
                lanEngine.clearError()
                isLanMatch = true
                step = OfflineStep.LAN_JOIN
            },
            onBack = onExitOffline
        )

        OfflineStep.LAN_HOST_SETUP -> LanHostSetupScreen(
            localIp = remember { LanNetworkUtils.getLocalIpv4Address() },
            onLaunchHost = { mode, maxPlayers ->
                lanEngine.hostRoom(callsign = callsign, mode = mode, maxPlayers = maxPlayers)
                step = OfflineStep.LAN_LOBBY
            },
            onBack = { step = OfflineStep.HUB }
        )

        OfflineStep.LAN_JOIN -> LanJoinScreen(
            discoveredRooms = discoveredRooms,
            isConnecting = isConnecting,
            errorMessage = lanError,
            onJoinRoom = { code, ip ->
                lanEngine.joinRoom(
                    callsign = callsign,
                    rawRoomCode = code,
                    rawHostIp = ip,
                    onSuccess = { step = OfflineStep.LAN_LOBBY },
                    onError = { /* Error rendered cleanly via lanError */ }
                )
            },
            onBack = {
                lanEngine.stopDiscovery()
                step = OfflineStep.HUB
            }
        )

        OfflineStep.LAN_LOBBY -> LanLobbyScreen(
            room = lanRoom,
            localPlayerId = lanEngine.localPlayerId,
            isHost = isHost,
            errorMessage = lanError,
            onToggleReady = { lanEngine.toggleReady() },
            onStartMatch = { lanEngine.startMatch() },
            onLeave = {
                lanEngine.leaveRoom()
                isLanMatch = false
                step = OfflineStep.HUB
            },
            onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
        )

        OfflineStep.CAMERA_PERMISSION -> CameraPermissionScreen(
            onPermissionResult = { granted ->
                cameraGranted = granted
                step = OfflineStep.CALIBRATION
            },
            onContinueSimulated = {
                cameraGranted = false
                step = OfflineStep.CALIBRATION
            },
            onBack = {
                step = if (isLanMatch && lanRoom != null) OfflineStep.LAN_LOBBY else OfflineStep.HUB
            }
        )

        OfflineStep.CALIBRATION -> ArenaCalibrationScreen(
            cameraEnabled = cameraGranted,
            initialAnchor = anchor,
            onSaveAnchor = { yaw, pitch, scale, locked ->
                anchor = SimulatedArenaAnchor(
                    yawOffsetDeg = yaw,
                    pitchOffsetDeg = pitch,
                    scaleFactor = scale,
                    qrLocked = locked
                )
            },
            onDeployBattle = { startBattleNow() },
            onBack = {
                step = if (isLanMatch && lanRoom != null) OfflineStep.LAN_LOBBY else OfflineStep.HUB
            }
        )

        OfflineStep.BATTLE -> ArBattleScreen(
            hud = hud,
            hapticsEnabled = true,
            overlayIntensity = 0.85f,
            targetScale = anchor.scaleFactor,
            onFire = { x, y -> fireAt(x, y) },
            onToggleAim = { hud = hud.copy(aimDownSights = !hud.aimDownSights) },
            onReload = {
                if (!hud.reloading && hud.ammo < hud.maxAmmo) {
                    reloadStartMs = System.currentTimeMillis()
                    audioEngine.playReload()
                    hud = hud.copy(reloading = true, reloadProgress = 0f)
                }
            },
            onExitBattle = {
                if (isLanMatch && isHost) {
                    lanEngine.endMatchEarly()
                } else {
                    finishMatch("DEFEAT")
                }
            },
            onMatchComplete = { step = OfflineStep.RESULT },
            onWorldHit = { nx, ny, hit -> handleWorldObjectHit(nx, ny, hit) },
            strictHumanOnly = isLanMatch && hud.cameraActive,
            onMissShot = { nx, ny -> consumeAmmoOnMiss(nx, ny) },
            onSelectWeapon = { w -> selectWeapon(w) }
        )

        OfflineStep.RESULT -> MatchResultScreen(
            summary = lastResult,
            onPlayAgain = {
                if (isLanMatch) {
                    if (isHost) lanEngine.startMatch()
                    else Toast.makeText(context, "Waiting for host to start rematch...", Toast.LENGTH_SHORT).show()
                } else {
                    startBattleNow()
                }
            },
            onReturnLobby = {
                if (isLanMatch && lanRoom != null) {
                    if (isHost) lanEngine.rematchToLobby()
                    step = OfflineStep.LAN_LOBBY
                } else {
                    step = OfflineStep.HUB
                }
            },
            onBackDashboard = {
                if (isLanMatch) {
                    lanEngine.leaveRoom()
                    isLanMatch = false
                }
                step = OfflineStep.HUB
            }
        )
    }
}
