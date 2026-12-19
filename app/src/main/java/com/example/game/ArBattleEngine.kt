package com.example.game

import com.example.data.GameMode
import com.example.data.RoomPlayer
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Modular interface representing shared AR spatial anchoring.
 * Prototype uses simulated arena coordinates / QR anchor calibration;
 * drop-in replaceable with Google ARCore Cloud Anchors or Unity AR Foundation.
 */
interface ArenaAnchorProvider {
    val anchorModeLabel: String
    val yawOffsetDeg: Float
    val pitchOffsetDeg: Float
    val scaleFactor: Float
}

data class SimulatedArenaAnchor(
    override val yawOffsetDeg: Float = 0f,
    override val pitchOffsetDeg: Float = 0f,
    override val scaleFactor: Float = 1f,
    val qrLocked: Boolean = false
) : ArenaAnchorProvider {
    override val anchorModeLabel: String =
        if (qrLocked) "QR ANCHOR LOCKED (SIMULATED)" else "MANUAL ANCHOR (SIMULATED)"
}

data class VirtualTarget(
    val id: String,
    val callsign: String,
    val isRemotePlayer: Boolean,
    val normX: Float, // 0f..1f viewport normalized position
    val normY: Float, // 0f..1f viewport normalized position
    val vx: Float,
    val vy: Float,
    val hp: Int = MAX_HP,
    val shield: Int = MAX_SHIELD,
    val distanceMeters: Float = 12f,
    val lastHitAtMs: Long = 0L,
    val eliminated: Boolean = false,
    val respawnAtMs: Long = 0L
) {
    companion object {
        const val MAX_HP = 200
        const val MAX_SHIELD = 50
        const val DAMAGE_PER_HIT = 20
        const val HEADSHOT_DAMAGE_PER_HIT = 50
    }
}

data class TargetHitResult(
    val target: VirtualTarget,
    val isHeadshot: Boolean,
    val damage: Int
)

data class ProjectileTracer(
    val id: Long,
    val targetNormX: Float,
    val targetNormY: Float,
    val hit: Boolean,
    val createdAtMs: Long
)

data class BattleFeedBanner(
    val id: Long,
    val text: String,
    val isCritical: Boolean = false,
    val createdAtMs: Long
)

data class BattleHudState(
    val mode: GameMode = GameMode.PRACTICE,
    val roomCode: String = "",
    val playerHp: Int = VirtualTarget.MAX_HP,
    val playerShield: Int = VirtualTarget.MAX_SHIELD,
    val selectedWeapon: WeaponType = WeaponType.PULSE_PISTOL,
    val ammo: Int = WeaponType.PULSE_PISTOL.maxAmmo,
    val maxAmmo: Int = WeaponType.PULSE_PISTOL.maxAmmo,
    val reloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val aimDownSights: Boolean = false,
    val cooldownFraction: Float = 0f,
    val targets: List<VirtualTarget> = emptyList(),
    val tracers: List<ProjectileTracer> = emptyList(),
    val hitMarkerAlpha: Float = 0f,
    val hitMarkerWasElimination: Boolean = false,
    val damageFlashAlpha: Float = 0f,
    val feedBanner: BattleFeedBanner? = null,
    val eliminations: Int = 0,
    val targetGoal: Int = 5,
    val deaths: Int = 0,
    val shotsFired: Int = 0,
    val shotsHit: Int = 0,
    val damageDealt: Int = 0,
    val elapsedSec: Int = 0,
    val matchFinished: Boolean = false,
    val winnerLabel: String = "",
    val cameraActive: Boolean = false,
    val anchorLabel: String = "MANUAL ANCHOR (SIMULATED)"
) {
    val accuracyPct: Int
        get() = if (shotsFired <= 0) 0 else ((shotsHit * 100) / shotsFired).coerceIn(0, 100)

    companion object {
        const val MAX_AMMO = 12
        const val RELOAD_DURATION_MS = 1400L
        const val SHOT_COOLDOWN_MS = 220L
        const val RETICLE_HIT_RADIUS_HIP = 0.14f
        const val RETICLE_HIT_RADIUS_ADS = 0.18f
    }
}

object ArBattleEngine {

    fun spawnPracticeTargets(count: Int = 3): List<VirtualTarget> {
        val names = listOf("SPECTRE-01", "WRAITH-04", "KESTREL-07", "VORTEX-09")
        return (0 until count).map { idx ->
            val startX = 0.25f + (idx * 0.24f)
            val startY = 0.34f + ((idx % 2) * 0.12f)
            VirtualTarget(
                id = "bot_$idx",
                callsign = names[idx % names.size],
                isRemotePlayer = false,
                normX = startX.coerceIn(0.16f, 0.84f),
                normY = startY.coerceIn(0.24f, 0.62f),
                vx = (if (idx % 2 == 0) 1f else -1f) * (0.09f + idx * 0.025f),
                vy = (if (idx % 2 == 0) 0.025f else -0.02f),
                hp = VirtualTarget.MAX_HP,
                shield = VirtualTarget.MAX_SHIELD,
                distanceMeters = 9f + idx * 4.5f
            )
        }
    }

    fun syncRemotePlayers(
        existing: List<VirtualTarget>,
        remotePlayers: List<RoomPlayer>,
        myUid: String
    ): List<VirtualTarget> {
        val others = remotePlayers.filter { it.userId != myUid }
        if (others.isEmpty()) return existing
        return others.mapIndexed { idx, rp ->
            val prev = existing.firstOrNull { it.id == rp.userId }
            val fallbackX = (0.28f + idx * 0.22f).coerceIn(0.16f, 0.84f)
            val fallbackY = (0.36f + (idx % 2) * 0.1f).coerceIn(0.24f, 0.6f)
            VirtualTarget(
                id = rp.userId,
                callsign = rp.callsign,
                isRemotePlayer = true,
                normX = prev?.normX ?: rp.posX.toFloat().coerceIn(0.16f, 0.84f).takeIf { it > 0.05f } ?: fallbackX,
                normY = prev?.normY ?: rp.posY.toFloat().coerceIn(0.24f, 0.62f).takeIf { it > 0.05f } ?: fallbackY,
                vx = prev?.vx ?: (if (idx % 2 == 0) 0.08f else -0.08f),
                vy = prev?.vy ?: 0.015f,
                hp = rp.hp.toInt().coerceIn(0, VirtualTarget.MAX_HP),
                shield = rp.shield.toInt().coerceIn(0, VirtualTarget.MAX_SHIELD),
                distanceMeters = 10f + idx * 3.5f,
                lastHitAtMs = prev?.lastHitAtMs ?: 0L,
                eliminated = rp.hp <= 0L
            )
        }
    }

    fun stepTargets(
        targets: List<VirtualTarget>,
        dtSec: Float,
        nowMs: Long,
        aimSlowdown: Boolean
    ): List<VirtualTarget> {
        val speedFactor = if (aimSlowdown) 0.48f else 1f
        return targets.map { t ->
            if (t.eliminated) {
                if (!t.isRemotePlayer && t.respawnAtMs in 1..nowMs) {
                    t.copy(
                        hp = VirtualTarget.MAX_HP,
                        shield = VirtualTarget.MAX_SHIELD,
                        eliminated = false,
                        respawnAtMs = 0L,
                        normX = 0.2f + Random.nextFloat() * 0.6f,
                        normY = 0.28f + Random.nextFloat() * 0.30f,
                        vx = (if (Random.nextBoolean()) 1f else -1f) * (0.09f + Random.nextFloat() * 0.06f)
                    )
                } else {
                    t
                }
            } else {
                var nx = t.normX + t.vx * dtSec * speedFactor
                var ny = t.normY + t.vy * dtSec * speedFactor
                var nvx = t.vx
                var nvy = t.vy
                if (nx < 0.14f || nx > 0.86f) {
                    nvx = -nvx
                    nx = nx.coerceIn(0.14f, 0.86f)
                }
                if (ny < 0.22f || ny > 0.60f) {
                    nvy = -nvy
                    ny = ny.coerceIn(0.22f, 0.60f)
                }
                t.copy(normX = nx, normY = ny, vx = nvx, vy = nvy)
            }
        }
    }

    fun findTargetInCrosshair(
        targets: List<VirtualTarget>,
        reticleX: Float,
        reticleY: Float,
        aimDownSights: Boolean
    ): VirtualTarget? = findTargetHit(targets, reticleX, reticleY, aimDownSights)?.target

    /**
     * Checks head zone (top 32% of target silhouette -> 50 dmg headshot)
     * vs body zone (lower portion -> 20 dmg body hit).
     */
    fun findTargetHit(
        targets: List<VirtualTarget>,
        reticleX: Float,
        reticleY: Float,
        aimDownSights: Boolean
    ): TargetHitResult? {
        val radius = if (aimDownSights) {
            BattleHudState.RETICLE_HIT_RADIUS_ADS
        } else {
            BattleHudState.RETICLE_HIT_RADIUS_HIP
        }
        val target = targets
            .filter { !it.eliminated }
            .minByOrNull { hypot(it.normX - reticleX, it.normY - reticleY) }
            ?.takeIf { hypot(it.normX - reticleX, it.normY - reticleY) <= radius }
            ?: return null

        val isHeadshot = reticleY <= target.normY - 0.025f &&
            kotlin.math.abs(reticleX - target.normX) <= radius * 0.65f
        val damage = if (isHeadshot) VirtualTarget.HEADSHOT_DAMAGE_PER_HIT else VirtualTarget.DAMAGE_PER_HIT
        return TargetHitResult(target = target, isHeadshot = isHeadshot, damage = damage)
    }

    /**
     * Applies strictly 20 damage (shield absorbs first, remaining spills to HP).
     * Mirrors backend combat validation specification.
     */
    fun applyDamage(hp: Int, shield: Int, damage: Int = VirtualTarget.DAMAGE_PER_HIT): Pair<Int, Int> {
        val shieldAbsorb = minOf(shield, damage)
        val remaining = damage - shieldAbsorb
        val newShield = (shield - shieldAbsorb).coerceAtLeast(0)
        val newHp = (hp - remaining).coerceAtLeast(0)
        return newHp to newShield
    }
}
