package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AbyssVoid
import com.example.ui.theme.AegisTeal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan

internal fun DrawScope.drawTacticalGlove(
    cx: Float,
    topY: Float,
    canvasH: Float,
    scale: Float,
    handOffsetX: Float,
    accentColor: Color,
    flash: Float
) {
    val glovePath = Path().apply {
        moveTo(cx - 46.dp.toPx() * scale + handOffsetX, canvasH + 68.dp.toPx())
        lineTo(cx - 42.dp.toPx() * scale + handOffsetX, topY + 132.dp.toPx() * scale)
        lineTo(cx - 18.dp.toPx() * scale + handOffsetX, topY + 116.dp.toPx() * scale)
        lineTo(cx + 56.dp.toPx() * scale + handOffsetX, topY + 124.dp.toPx() * scale)
        lineTo(cx + 76.dp.toPx() * scale + handOffsetX, canvasH + 68.dp.toPx())
        close()
    }
    drawPath(
        path = glovePath,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF0C111A), Color(0xFF1E2634), Color(0xFF090D14)),
            start = Offset(cx - 40.dp.toPx(), topY + 116.dp.toPx()),
            end = Offset(cx + 68.dp.toPx(), canvasH + 40.dp.toPx())
        )
    )
    for (k in 0..2) {
        val ky = topY + (138 + k * 20).dp.toPx() * scale
        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF283448), Color(0xFF3E4E68), Color(0xFF1A2230))
            ),
            topLeft = Offset(cx - 32.dp.toPx() * scale + handOffsetX, ky),
            size = Size(68.dp.toPx() * scale, 12.dp.toPx() * scale),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawLine(
            color = accentColor.copy(alpha = 0.25f + flash * 0.45f),
            start = Offset(cx - 26.dp.toPx() * scale + handOffsetX, ky + 1.dp.toPx()),
            end = Offset(cx + 30.dp.toPx() * scale + handOffsetX, ky + 1.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )
    }
    drawRoundRect(
        color = Color(0xFF111826),
        topLeft = Offset(cx - 46.dp.toPx() * scale + handOffsetX, topY + 198.dp.toPx() * scale),
        size = Size(116.dp.toPx() * scale, 18.dp.toPx() * scale),
        cornerRadius = CornerRadius(5f, 5f)
    )
    drawLine(
        color = accentColor.copy(alpha = 0.55f),
        start = Offset(cx - 40.dp.toPx() * scale + handOffsetX, topY + 206.dp.toPx() * scale),
        end = Offset(cx + 62.dp.toPx() * scale + handOffsetX, topY + 206.dp.toPx() * scale),
        strokeWidth = 2.dp.toPx()
    )
}

internal fun DrawScope.drawAmmoLedStrip(
    cx: Float,
    barY: Float,
    scale: Float,
    ammoFraction: Float,
    reloading: Boolean,
    reloadProgress: Float,
    accentColor: Color,
    segCount: Int = 6,
    barTotalWidthDp: Float = 54f
) {
    val barTotalW = barTotalWidthDp.dp.toPx() * scale
    val segGap = 2.5.dp.toPx() * scale
    val segW = (barTotalW - segGap * (segCount - 1)) / segCount
    val barX = cx - barTotalW / 2f
    drawRoundRect(
        color = AbyssVoid.copy(alpha = 0.92f),
        topLeft = Offset(barX - 4.dp.toPx(), barY - 4.dp.toPx()),
        size = Size(barTotalW + 8.dp.toPx(), 16.dp.toPx() * scale),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    val fillFrac = if (reloading) reloadProgress else ammoFraction.coerceIn(0f, 1f)
    val litCount = (fillFrac * segCount).toInt().coerceIn(0, segCount)
    for (i in 0 until segCount) {
        drawRoundRect(
            color = if (i < litCount) accentColor else Color(0xFF1F2D42),
            topLeft = Offset(barX + i * (segW + segGap), barY),
            size = Size(segW, 8.dp.toPx() * scale),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
    }
}

/**
 * Wide, chunky short-range plasma Scatter Shotgun with twin vents and ribbed pump shroud.
 */
internal fun DrawScope.drawScatterShotgun(
    cx: Float,
    topY: Float,
    canvasH: Float,
    scale: Float,
    slideBlowback: Float,
    accentColor: Color,
    flash: Float,
    corePulse: Float,
    barrelHeat: Float,
    ammoFraction: Float,
    reloading: Boolean,
    reloadProgress: Float
) {
    val gunAccent = if (reloading) HazardAmber else HazardAmber
    // Wide armored hand holding pump grip & receiver
    drawTacticalGlove(cx, topY + 28.dp.toPx() * scale, canvasH, scale, 18.dp.toPx() * scale, gunAccent, flash)

    // Wide lower polymer receiver + dual heat sinks
    val bodyW = 54.dp.toPx() * scale
    val bodyTop = topY + 26.dp.toPx() * scale
    val bodyBot = topY + 220.dp.toPx() * scale
    val bodyPath = Path().apply {
        moveTo(cx - bodyW * 0.62f, topY + 4.dp.toPx() * scale)
        lineTo(cx + bodyW * 0.62f, topY + 4.dp.toPx() * scale)
        lineTo(cx + bodyW * 0.96f, bodyTop + 32.dp.toPx() * scale)
        lineTo(cx + bodyW, bodyBot)
        lineTo(cx - bodyW, bodyBot)
        lineTo(cx - bodyW * 0.96f, bodyTop + 32.dp.toPx() * scale)
        close()
    }
    drawPath(
        path = bodyPath,
        brush = Brush.horizontalGradient(
            listOf(Color(0xFF10151E), Color(0xFF283446), Color(0xFF42546F), Color(0xFF222D3D), Color(0xFF0A0F16)),
            startX = cx - bodyW,
            endX = cx + bodyW
        )
    )
    drawPath(bodyPath, color = Color(0xFF6B85AA).copy(alpha = 0.55f), style = Stroke(width = 1.6.dp.toPx()))

    // Heavy ribbed pump action shroud (slides back on recoil!)
    val pumpY = topY + 38.dp.toPx() * scale + slideBlowback * 1.15f
    drawRoundRect(
        brush = Brush.horizontalGradient(listOf(Color(0xFF0B1018), Color(0xFF2B3544), Color(0xFF141B26))),
        topLeft = Offset(cx - 48.dp.toPx() * scale, pumpY),
        size = Size(96.dp.toPx() * scale, 52.dp.toPx() * scale),
        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
    )
    for (r in 0..4) {
        val ry = pumpY + (8 + r * 9).dp.toPx() * scale
        drawLine(
            color = Color(0xFF080C12),
            start = Offset(cx - 42.dp.toPx() * scale, ry),
            end = Offset(cx + 42.dp.toPx() * scale, ry),
            strokeWidth = 3.dp.toPx() * scale,
            cap = StrokeCap.Round
        )
    }

    // Twin wide plasma shotgun barrels + glowing muzzle crown
    for (side in listOf(-1f, 1f)) {
        val bx = cx + side * 14.dp.toPx() * scale
        drawRoundRect(
            color = Color(0xFF080D14),
            topLeft = Offset(bx - 12.dp.toPx() * scale, topY - 4.dp.toPx() * scale),
            size = Size(24.dp.toPx() * scale, 48.dp.toPx() * scale),
            cornerRadius = CornerRadius(5f, 5f)
        )
        drawCircle(
            color = if (flash > 0.1f) IceWhite else if (barrelHeat > 0.35f) Color(0xFFFFA552) else gunAccent,
            radius = 8.5.dp.toPx() * scale,
            center = Offset(bx, topY + 2.dp.toPx() * scale)
        )
        drawCircle(
            color = AbyssVoid,
            radius = 4.5.dp.toPx() * scale,
            center = Offset(bx, topY + 2.dp.toPx() * scale)
        )
    }

    // Glowing plasma cooling vents on top rail
    for (side in listOf(-1f, 1f)) {
        drawLine(
            color = accentColor.copy(alpha = 0.72f * corePulse),
            start = Offset(cx + side * 32.dp.toPx() * scale, topY + 18.dp.toPx() * scale),
            end = Offset(cx + side * 38.dp.toPx() * scale, topY + 98.dp.toPx() * scale),
            strokeWidth = 4.dp.toPx() * scale,
            cap = StrokeCap.Round
        )
    }

    // Flash warm reflection across wide shroud
    if (flash > 0.05f) {
        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(
                listOf(Color(0xFFFFD166).copy(alpha = flash * 0.52f), Color.Transparent),
                startY = topY,
                endY = topY + 110.dp.toPx() * scale
            )
        )
    }

    drawAmmoLedStrip(cx, topY + 112.dp.toPx() * scale, scale, ammoFraction, reloading, reloadProgress, accentColor, segCount = 6, barTotalWidthDp = 64f)
}

/**
 * Compact rapid-fire sci-fi Vector Submachine Gun with vented shroud and raised micro-dot optic.
 */
internal fun DrawScope.drawVectorSmg(
    cx: Float,
    topY: Float,
    canvasH: Float,
    scale: Float,
    slideBlowback: Float,
    accentColor: Color,
    flash: Float,
    corePulse: Float,
    barrelHeat: Float,
    ammoFraction: Float,
    reloading: Boolean,
    reloadProgress: Float
) {
    drawTacticalGlove(cx, topY + 22.dp.toPx() * scale, canvasH, scale, 16.dp.toPx() * scale, accentColor, flash)

    // Boxy futuristic SMG receiver body
    val bodyW = 36.dp.toPx() * scale
    val smgPath = Path().apply {
        moveTo(cx - bodyW * 0.58f, topY + 10.dp.toPx() * scale)
        lineTo(cx + bodyW * 0.58f, topY + 10.dp.toPx() * scale)
        lineTo(cx + bodyW * 0.96f, topY + 52.dp.toPx() * scale)
        lineTo(cx + bodyW * 1.05f, topY + 204.dp.toPx() * scale)
        lineTo(cx - bodyW * 1.05f, topY + 204.dp.toPx() * scale)
        lineTo(cx - bodyW * 0.96f, topY + 52.dp.toPx() * scale)
        close()
    }
    drawPath(
        path = smgPath,
        brush = Brush.horizontalGradient(
            listOf(Color(0xFF0E1624), Color(0xFF283A52), Color(0xFF476385), Color(0xFF203046), Color(0xFF090F1A)),
            startX = cx - bodyW,
            endX = cx + bodyW
        )
    )
    drawPath(smgPath, color = NeonCyan.copy(alpha = 0.42f), style = Stroke(width = 1.4.dp.toPx()))

    // Side-mounted high-capacity plasma battery mag sticking out left side
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF1A283A), accentColor.copy(alpha = 0.4f), Color(0xFF0C1420))),
        topLeft = Offset(cx - bodyW * 1.56f, topY + 74.dp.toPx() * scale + slideBlowback * 0.25f),
        size = Size(24.dp.toPx() * scale, 52.dp.toPx() * scale),
        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
    )

    // Perforated cooling slots along upper barrel shroud
    val shroudY = topY + 16.dp.toPx() * scale + slideBlowback * 0.65f
    for (i in 0..4) {
        val sy = shroudY + (i * 11).dp.toPx() * scale
        drawRoundRect(
            color = accentColor.copy(alpha = (0.5f + flash * 0.4f) * corePulse),
            topLeft = Offset(cx - 18.dp.toPx() * scale, sy),
            size = Size(36.dp.toPx() * scale, 4.dp.toPx() * scale),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
    }

    // Stubby rapid-fire muzzle brake
    drawRoundRect(
        color = Color(0xFF070C14),
        topLeft = Offset(cx - 10.dp.toPx() * scale, topY - 2.dp.toPx() * scale),
        size = Size(20.dp.toPx() * scale, 16.dp.toPx() * scale),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawCircle(
        color = if (flash > 0.1f) IceWhite else if (barrelHeat > 0.3f) Color(0xFFFFA552) else accentColor,
        radius = 6.dp.toPx() * scale,
        center = Offset(cx, topY + 2.dp.toPx() * scale)
    )
    drawCircle(color = AbyssVoid, radius = 2.8.dp.toPx() * scale, center = Offset(cx, topY + 2.dp.toPx() * scale))

    // Compact raised micro-dot optic
    val opticY = topY + 66.dp.toPx() * scale + slideBlowback * 0.4f
    drawRoundRect(
        color = NeonCyan.copy(alpha = 0.14f),
        topLeft = Offset(cx - 16.dp.toPx() * scale, opticY),
        size = Size(32.dp.toPx() * scale, 22.dp.toPx() * scale),
        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
    )
    drawRoundRect(
        color = Color(0xFF6B85AA),
        topLeft = Offset(cx - 16.dp.toPx() * scale, opticY),
        size = Size(32.dp.toPx() * scale, 22.dp.toPx() * scale),
        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
        style = Stroke(width = 1.6.dp.toPx())
    )
    drawCircle(color = IceWhite, radius = 2.2.dp.toPx() * scale, center = Offset(cx, opticY + 11.dp.toPx() * scale))

    drawAmmoLedStrip(cx, topY + 106.dp.toPx() * scale, scale, ammoFraction, reloading, reloadProgress, accentColor, segCount = 8, barTotalWidthDp = 58f)
}

/**
 * Sleek mid-range tactical Apex Assault Rifle with elongated shroud and prism holo optic.
 */
internal fun DrawScope.drawApexRifle(
    cx: Float,
    topY: Float,
    canvasH: Float,
    scale: Float,
    slideBlowback: Float,
    accentColor: Color,
    flash: Float,
    corePulse: Float,
    barrelHeat: Float,
    ammoFraction: Float,
    reloading: Boolean,
    reloadProgress: Float
) {
    drawTacticalGlove(cx, topY + 46.dp.toPx() * scale, canvasH, scale, 16.dp.toPx() * scale, accentColor, flash)

    // Elongated carbon upper receiver & handguard
    val barrelTop = topY
    val rW = 34.dp.toPx() * scale
    val handguard = Path().apply {
        moveTo(cx - 13.dp.toPx() * scale, barrelTop + 6.dp.toPx() * scale)
        lineTo(cx + 13.dp.toPx() * scale, barrelTop + 6.dp.toPx() * scale)
        lineTo(cx + rW * 0.92f, barrelTop + 88.dp.toPx() * scale)
        lineTo(cx + rW * 1.15f, barrelTop + 250.dp.toPx() * scale)
        lineTo(cx - rW * 1.15f, barrelTop + 250.dp.toPx() * scale)
        lineTo(cx - rW * 0.92f, barrelTop + 88.dp.toPx() * scale)
        close()
    }
    drawPath(
        path = handguard,
        brush = Brush.horizontalGradient(
            listOf(Color(0xFF0C121D), Color(0xFF233247), Color(0xFF4C6484), Color(0xFF243449), Color(0xFF090E16)),
            startX = cx - rW,
            endX = cx + rW
        )
    )
    drawPath(handguard, color = Color(0xFF6B85AA).copy(alpha = 0.52f), style = Stroke(width = 1.4.dp.toPx()))

    // Twin sleek cooling fins running down long barrel
    for (side in listOf(-1f, 1f)) {
        drawLine(
            color = AegisTeal.copy(alpha = 0.72f * corePulse),
            start = Offset(cx + side * 12.dp.toPx() * scale, barrelTop + 18.dp.toPx() * scale),
            end = Offset(cx + side * 28.dp.toPx() * scale, barrelTop + 122.dp.toPx() * scale),
            strokeWidth = 3.dp.toPx() * scale,
            cap = StrokeCap.Round
        )
    }

    // Muzzle flash hider crown
    drawRoundRect(
        color = Color(0xFF070C14),
        topLeft = Offset(cx - 10.dp.toPx() * scale, barrelTop - 4.dp.toPx() * scale),
        size = Size(20.dp.toPx() * scale, 16.dp.toPx() * scale),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawCircle(
        color = if (flash > 0.1f) IceWhite else if (barrelHeat > 0.35f) Color(0xFFFFA552) else accentColor,
        radius = 6.dp.toPx() * scale,
        center = Offset(cx, barrelTop + 2.dp.toPx() * scale)
    )
    drawCircle(color = AbyssVoid, radius = 2.6.dp.toPx() * scale, center = Offset(cx, barrelTop + 2.dp.toPx() * scale))

    // Illuminated Mid-Range Prism Optic Hood
    val opticY = barrelTop + 86.dp.toPx() * scale + slideBlowback * 0.45f
    drawRoundRect(
        color = Color(0xFF101927),
        topLeft = Offset(cx - 24.dp.toPx() * scale, opticY - 4.dp.toPx()),
        size = Size(48.dp.toPx() * scale, 34.dp.toPx() * scale),
        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
    )
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(NeonCyan.copy(alpha = 0.22f), ElectricBlue.copy(alpha = 0.08f))),
        topLeft = Offset(cx - 19.dp.toPx() * scale, opticY + 1.dp.toPx()),
        size = Size(38.dp.toPx() * scale, 24.dp.toPx() * scale),
        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
    )
    drawRoundRect(
        color = Color(0xFF6B85AA),
        topLeft = Offset(cx - 19.dp.toPx() * scale, opticY + 1.dp.toPx()),
        size = Size(38.dp.toPx() * scale, 24.dp.toPx() * scale),
        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
        style = Stroke(width = 1.6.dp.toPx())
    )
    val dc = Offset(cx, opticY + 13.dp.toPx() * scale)
    drawCircle(color = HazardAmber, radius = 2.2.dp.toPx() * scale, center = dc)
    drawLine(NeonCyan, Offset(dc.x - 10.dp.toPx(), dc.y), Offset(dc.x - 4.dp.toPx(), dc.y), 1.4.dp.toPx())
    drawLine(NeonCyan, Offset(dc.x + 4.dp.toPx(), dc.y), Offset(dc.x + 10.dp.toPx(), dc.y), 1.4.dp.toPx())

    if (flash > 0.05f) {
        drawPath(
            path = handguard,
            brush = Brush.verticalGradient(
                listOf(Color(0xFFFFD166).copy(alpha = flash * 0.48f), Color.Transparent),
                startY = barrelTop,
                endY = barrelTop + 120.dp.toPx() * scale
            )
        )
    }

    drawAmmoLedStrip(cx, barrelTop + 136.dp.toPx() * scale, scale, ammoFraction, reloading, reloadProgress, accentColor, segCount = 6, barTotalWidthDp = 58f)
}

/**
 * Long-range precision Rail Sniper with twin glowing magnetic accelerator rails & sniper scope tube.
 */
internal fun DrawScope.drawRailSniper(
    cx: Float,
    topY: Float,
    canvasH: Float,
    scale: Float,
    slideBlowback: Float,
    accentColor: Color,
    flash: Float,
    corePulse: Float,
    barrelHeat: Float,
    ammoFraction: Float,
    reloading: Boolean,
    reloadProgress: Float
) {
    drawTacticalGlove(cx, topY + 72.dp.toPx() * scale, canvasH, scale, 16.dp.toPx() * scale, accentColor, flash)

    // Twin elongated magnetic accelerator rail prongs extending forward
    val railEndY = topY + 150.dp.toPx() * scale
    for (side in listOf(-1f, 1f)) {
        val prong = Path().apply {
            moveTo(cx + side * 6.dp.toPx() * scale, topY)
            lineTo(cx + side * 14.dp.toPx() * scale, topY + 8.dp.toPx() * scale)
            lineTo(cx + side * 24.dp.toPx() * scale, railEndY)
            lineTo(cx + side * 10.dp.toPx() * scale, railEndY)
            close()
        }
        drawPath(
            path = prong,
            brush = Brush.horizontalGradient(listOf(Color(0xFF141E2E), Color(0xFF425A7C), Color(0xFF101826)))
        )
        drawPath(prong, color = NeonCyan.copy(alpha = 0.55f), style = Stroke(width = 1.2.dp.toPx()))
    }

    // Glowing central electromagnetic plasma spine visible between rails!
    drawLine(
        color = (if (flash > 0.1f) IceWhite else NeonCyan).copy(alpha = 0.35f + 0.45f * corePulse),
        start = Offset(cx, topY + 4.dp.toPx() * scale),
        end = Offset(cx, railEndY + 20.dp.toPx() * scale),
        strokeWidth = 7.dp.toPx() * scale,
        cap = StrokeCap.Round
    )
    drawLine(
        color = if (flash > 0.1f) IceWhite else AegisTeal,
        start = Offset(cx, topY + 4.dp.toPx() * scale),
        end = Offset(cx, railEndY + 20.dp.toPx() * scale),
        strokeWidth = 2.6.dp.toPx() * scale,
        cap = StrokeCap.Round
    )

    // Heavy rear sniper chassis
    val chW = 40.dp.toPx() * scale
    val chassis = Path().apply {
        moveTo(cx - 26.dp.toPx() * scale, topY + 128.dp.toPx() * scale)
        lineTo(cx + 26.dp.toPx() * scale, topY + 128.dp.toPx() * scale)
        lineTo(cx + chW, topY + 290.dp.toPx() * scale)
        lineTo(cx - chW, topY + 290.dp.toPx() * scale)
        close()
    }
    drawPath(
        path = chassis,
        brush = Brush.horizontalGradient(
            listOf(Color(0xFF0A101B), Color(0xFF283A52), Color(0xFF4B6688), Color(0xFF1F2E44), Color(0xFF080C14))
        )
    )

    // Tubular high-zoom sniper scope with cyan lens glint
    val scopeY = topY + 114.dp.toPx() * scale + slideBlowback * 0.55f
    drawCircle(color = Color(0xFF0B111C), radius = 26.dp.toPx() * scale, center = Offset(cx, scopeY))
    drawCircle(
        brush = Brush.radialGradient(
            listOf(NeonCyan.copy(alpha = 0.28f), Color(0xFF0B1828), Color(0xFF050A12)),
            center = Offset(cx - 4.dp.toPx(), scopeY - 4.dp.toPx()),
            radius = 22.dp.toPx() * scale
        ),
        radius = 21.dp.toPx() * scale,
        center = Offset(cx, scopeY)
    )
    drawCircle(
        color = Color(0xFF7B98BE),
        radius = 22.dp.toPx() * scale,
        center = Offset(cx, scopeY),
        style = Stroke(width = 2.dp.toPx())
    )
    // Scope crosshair dot & subtle glare
    drawLine(NeonCyan.copy(alpha = 0.7f), Offset(cx - 14.dp.toPx(), scopeY), Offset(cx + 14.dp.toPx(), scopeY), 1.dp.toPx())
    drawLine(NeonCyan.copy(alpha = 0.7f), Offset(cx, scopeY - 14.dp.toPx()), Offset(cx, scopeY + 14.dp.toPx()), 1.dp.toPx())
    drawCircle(color = if (barrelHeat > 0.35f) HazardAmber else IceWhite, radius = 2.dp.toPx() * scale, center = Offset(cx, scopeY))

    // Glowing muzzle discharge node
    drawCircle(
        color = if (flash > 0.1f) IceWhite else if (barrelHeat > 0.3f) Color(0xFFFFA552) else NeonCyan,
        radius = 6.dp.toPx() * scale,
        center = Offset(cx, topY + 2.dp.toPx() * scale)
    )

    drawAmmoLedStrip(cx, topY + 154.dp.toPx() * scale, scale, ammoFraction, reloading, reloadProgress, accentColor, segCount = 5, barTotalWidthDp = 58f)
}
