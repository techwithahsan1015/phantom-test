package com.example.game

/**
 * Futuristic sci-fi energy weapon arsenal spanning short, close-rapid, mid, and long range.
 * Each weapon has distinct ammo capacity, fire rate, reload duration, recoil feel,
 * muzzle blast/smoke scaling, and barrel-tip coordinates.
 */
enum class WeaponType(
    val shortName: String,
    val displayName: String,
    val rangeTag: String,
    val maxAmmo: Int,
    val cooldownMs: Long,
    val reloadMs: Long,
    val recoilScale: Float,
    val flashScale: Float,
    val smokeScale: Float,
    val muzzleYOffsetNorm: Float, // negative = longer barrel higher on screen
    val isHeavyAccent: Boolean = false,
    val isFullAuto: Boolean = false
) {
    SCATTER_SHOTGUN(
        shortName = "SHOTGUN",
        displayName = "SCATTER SHOTGUN",
        rangeTag = "SHORT",
        maxAmmo = 6,
        cooldownMs = 540L,
        reloadMs = 1750L,
        recoilScale = 1.55f,
        flashScale = 1.50f,
        smokeScale = 1.55f,
        muzzleYOffsetNorm = -0.02f,
        isHeavyAccent = true
    ),
    VECTOR_SMG(
        shortName = "SMG",
        displayName = "VECTOR SMG",
        rangeTag = "CLOSE",
        maxAmmo = 24,
        cooldownMs = 105L,
        reloadMs = 1500L,
        recoilScale = 0.72f,
        flashScale = 0.88f,
        smokeScale = 0.85f,
        muzzleYOffsetNorm = -0.01f,
        isFullAuto = true
    ),
    PULSE_PISTOL(
        shortName = "PISTOL",
        displayName = "PULSE PISTOL",
        rangeTag = "STD",
        maxAmmo = 12,
        cooldownMs = 220L,
        reloadMs = 1350L,
        recoilScale = 1.0f,
        flashScale = 1.0f,
        smokeScale = 1.0f,
        muzzleYOffsetNorm = 0f
    ),
    APEX_RIFLE(
        shortName = "RIFLE",
        displayName = "APEX RIFLE",
        rangeTag = "MID",
        maxAmmo = 18,
        cooldownMs = 175L,
        reloadMs = 1650L,
        recoilScale = 1.12f,
        flashScale = 1.15f,
        smokeScale = 1.12f,
        muzzleYOffsetNorm = -0.06f,
        isFullAuto = true
    ),
    RAIL_SNIPER(
        shortName = "SNIPER",
        displayName = "RAIL SNIPER",
        rangeTag = "LONG",
        maxAmmo = 5,
        cooldownMs = 740L,
        reloadMs = 2050L,
        recoilScale = 1.75f,
        flashScale = 1.42f,
        smokeScale = 1.35f,
        muzzleYOffsetNorm = -0.10f,
        isHeavyAccent = true
    );
}
