package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.data.GameMode
import com.example.data.MatchResultSummary
import com.example.game.ArBattleEngine
import com.example.game.BattleAudioEngine
import com.example.game.BattleFeedBanner
import com.example.game.BattleHudState
import com.example.game.ProjectileTracer
import com.example.game.SimulatedArenaAnchor
import com.example.game.VirtualTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private enum class OfflineStep {
    CAMERA_PERMISSION,
    CALIBRATION,
    BATTLE,
    RESULT
}

/**
 * Self-contained offline AR Practice flow used when a build is launched without
 * Firebase configuration (e.g., APKs compiled in CI without google-services.json).
 * Reuses the real ArBattleEngine, BattleAudioEngine, and CameraX viewport with zero
 * cloud/Firebase calls so the app opens cleanly and stays playable on device.
 */
@Composable
fun OfflinePracticeShell(onExitOffline: () -> Unit) {
    val audioEngine = remember { BattleAudioEngine() }
    var step by rememberSaveable { mutableStateOf(OfflineStep.CAMERA_PERMISSION) }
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

    fun finishMatch(winnerLabel: String) {
        if (hud.matchFinished) return
        val duration = ((System.currentTimeMillis() - matchStartMs) / 1000L).coerceAtLeast(1L).toInt()
        val summary = MatchResultSummary(
            mode = GameMode.PRACTICE,
            roomCode = "",
            result = winnerLabel,
            eliminations = hud.eliminations,
            deaths = hud.deaths,
            shotsFired = hud.shotsFired,
            shotsHit = hud.shotsHit,
            damageDealt = hud.damageDealt,
            durationSec = duration,
            xpEarned = if (winnerLabel == "VICTORY") 120 + hud.eliminations * 25 else 40 + hud.eliminations * 15,
            previousLevel = 1,
            newLevel = 1,
            isMultiplayer = false
        )
        hud = hud.copy(matchFinished = true, winnerLabel = winnerLabel, elapsedSec = duration)
        lastResult = summary
    }

    fun startPracticeMatch() {
        val now = System.currentTimeMillis()
        matchStartMs = now
        lastShotTimeMs = 0L
        reloadStartMs = 0L
        lastResult = null
        hud = BattleHudState(
            mode = GameMode.PRACTICE,
            roomCode = "",
            playerHp = VirtualTarget.MAX_HP,
            playerShield = VirtualTarget.MAX_SHIELD,
            ammo = BattleHudState.MAX_AMMO,
            maxAmmo = BattleHudState.MAX_AMMO,
            targets = ArBattleEngine.spawnPracticeTargets(3),
            targetGoal = 5,
            cameraActive = cameraGranted,
            anchorLabel = anchor.anchorModeLabel
        )
        battleRunId++
        step = OfflineStep.BATTLE
    }

    fun fireAt(normX: Float, normY: Float): Boolean {
        val current = hud
        if (current.matchFinished) return false
        val now = System.currentTimeMillis()
        if (current.reloading) return false
        if (now - lastShotTimeMs < BattleHudState.SHOT_COOLDOWN_MS) return false
        if (current.ammo <= 0) {
            audioEngine.playEmptyClick()
            reloadStartMs = now
            audioEngine.playReload()
            hud = current.copy(reloading = true, reloadProgress = 0f)
            return false
        }

        lastShotTimeMs = now
        val hitTarget = ArBattleEngine.findTargetInCrosshair(
            targets = current.targets,
            reticleX = normX,
            reticleY = normY,
            aimDownSights = current.aimDownSights
        )
        val tracer = ProjectileTracer(
            id = ++tracerSeq,
            targetNormX = normX,
            targetNormY = normY,
            hit = hitTarget != null,
            createdAtMs = now
        )
        val updatedTracers = (current.tracers + tracer).takeLast(10)

        audioEngine.playLaserShot()

        if (hitTarget == null) {
            hud = current.copy(
                ammo = current.ammo - 1,
                shotsFired = current.shotsFired + 1,
                cooldownFraction = 1f,
                tracers = updatedTracers
            )
            return false
        }

        val (newHp, newShield) = ArBattleEngine.applyDamage(
            hp = hitTarget.hp,
            shield = hitTarget.shield,
            damage = VirtualTarget.DAMAGE_PER_HIT
        )
        val eliminated = newHp <= 0
        if (eliminated) {
            audioEngine.playElimination()
        } else {
            audioEngine.playHitConfirm()
        }

        val newTargets = current.targets.map { t ->
            if (t.id == hitTarget.id) {
                t.copy(
                    hp = newHp,
                    shield = newShield,
                    lastHitAtMs = now,
                    eliminated = eliminated,
                    respawnAtMs = if (eliminated) now + 2200L else 0L
                )
            } else {
                t
            }
        }
        val newElims = current.eliminations + if (eliminated) 1 else 0
        val banner = BattleFeedBanner(
            id = ++bannerSeq,
            text = if (eliminated) "${hitTarget.callsign} ELIMINATED" else "HIT -20 (${hitTarget.callsign})",
            isCritical = eliminated,
            createdAtMs = now
        )
        hud = current.copy(
            ammo = current.ammo - 1,
            shotsFired = current.shotsFired + 1,
            shotsHit = current.shotsHit + 1,
            damageDealt = current.damageDealt + VirtualTarget.DAMAGE_PER_HIT,
            eliminations = newElims,
            targets = newTargets,
            tracers = updatedTracers,
            cooldownFraction = 1f,
            hitMarkerAlpha = 1f,
            hitMarkerWasElimination = eliminated,
            feedBanner = banner
        )
        if (newElims >= current.targetGoal) {
            finishMatch("VICTORY")
        }
        return true
    }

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
                val cooldown = (1f - (now - lastShotTimeMs).toFloat() / BattleHudState.SHOT_COOLDOWN_MS)
                    .coerceIn(0f, 1f)
                val reloadProg = if (s.reloading) {
                    ((now - reloadStartMs).toFloat() / BattleHudState.RELOAD_DURATION_MS).coerceIn(0f, 1f)
                } else 0f
                val finishReload = s.reloading && reloadProg >= 1f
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

    BackHandler(enabled = step == OfflineStep.CAMERA_PERMISSION, onBack = onExitOffline)

    when (step) {
        OfflineStep.CAMERA_PERMISSION -> CameraPermissionScreen(
            onPermissionResult = { granted ->
                cameraGranted = granted
                step = OfflineStep.CALIBRATION
            },
            onContinueSimulated = {
                cameraGranted = false
                step = OfflineStep.CALIBRATION
            },
            onBack = onExitOffline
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
            onDeployBattle = { startPracticeMatch() },
            onBack = onExitOffline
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
            onExitBattle = { finishMatch("DEFEAT") },
            onMatchComplete = { step = OfflineStep.RESULT }
        )

        OfflineStep.RESULT -> MatchResultScreen(
            summary = lastResult,
            onPlayAgain = { startPracticeMatch() },
            onReturnLobby = onExitOffline,
            onBackDashboard = onExitOffline
        )
    }
}
