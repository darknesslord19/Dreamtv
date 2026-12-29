// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Signature Mornye scalloped seal polygon shape (used on Hero Play badge,
 * featured mix download cutout, Top Artists avatars, Storage/Backup/About seals).
 */
class MornyeScallopShape(
    private val lobes: Int = 10,
    private val depth: Float = 0.085f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(cx, cy)
        val path = Path()
        val steps = 120
        for (i in 0..steps) {
            val angle = (2.0 * PI * i) / steps
            val r = radius * (1f - depth + depth * cos(lobes * angle).toFloat())
            val x = cx + r * cos(angle).toFloat()
            val y = cy + r * sin(angle).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

enum class KizakuIllustrationKind {
    THEME_HILLS,
    APPEARANCE_PHONE,
    LAYOUT_GRID,
    PLAYER_ART,
    PLAYBACK_WAVEFORM,
    EQUALIZER_BARS,
    LYRICS_LINES,
    DEVICES_WIREFRAME,
    PODCASTS_STACK,
    DOWNLOADS_STACK,
    FILES_PILL,
    EXTENSIONS_BADGES,
    GENERAL_NAV_PILL,
    STORAGE_SEAL,
    BACKUP_SEAL,
    ACCOUNTS_BADGES,
    ABOUT_SEAL,
    AI_CURATOR_VINYL,
    CLOUD_DEBRID,
    CONTENT_CATALOG,
    NET_SHIELD,
    APP_UI_STYLE,
    NAV_BAR_PREVIEW,
    CUSTOM_LOGO,
    GLASS_MOTION,
    CHROMA_WAVE,
    DOCK_FORGE,
    POSTER_FRAMES,
    DETAIL_STAGE,
    LANGUAGE_GLOBE
}

private fun DrawScope.drawScallop(
    center: Offset,
    radius: Float,
    color: Color,
    lobes: Int = 10,
    depth: Float = 0.09f
) {
    val path = Path()
    val steps = 96
    for (i in 0..steps) {
        val angle = (2.0 * PI * i) / steps
        val r = radius * (1f - depth + depth * cos(lobes * angle).toFloat())
        val x = center.x + r * cos(angle).toFloat()
        val y = center.y + r * sin(angle).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}

@Composable
fun KizakuMintIllustration(
    kind: KizakuIllustrationKind,
    isLight: Boolean,
    modifier: Modifier = Modifier,
    animated: Boolean = true
) {
    val forest = if (isLight) Color(0xFF3E5146) else Color(0xFF9AC6AA)
    val deep = if (isLight) Color(0xFF28362E) else Color(0xFFCEE3D5)
    val sage = if (isLight) Color(0xFFB8CEBF) else Color(0xFF314539)
    val softSage = if (isLight) Color(0xFFD5E4DA) else Color(0xFF223029)
    val chipWhite = if (isLight) Color(0xFFFDFEFE) else Color(0xFF1A251F)
    val mintPop = if (isLight) Color(0xFFC5DACB) else Color(0xFF3E5748)

    val phase = if (animated && (kind == KizakuIllustrationKind.PLAYBACK_WAVEFORM ||
            kind == KizakuIllustrationKind.EQUALIZER_BARS ||
            kind == KizakuIllustrationKind.CHROMA_WAVE)
    ) {
        val inf = rememberInfiniteTransition(label = "kizaku_mint_art")
        val p by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        p
    } else {
        0f
    }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (kind) {
                KizakuIllustrationKind.THEME_HILLS -> {
                    val hill1 = Path().apply {
                        moveTo(w * 0.25f, h)
                        cubicTo(w * 0.45f, h * 0.45f, w * 0.62f, h * 0.72f, w * 0.80f, h * 0.34f)
                        lineTo(w, h * 0.22f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(hill1, color = sage.copy(alpha = 0.7f))
                    val hill2 = Path().apply {
                        moveTo(w * 0.45f, h)
                        cubicTo(w * 0.62f, h * 0.58f, w * 0.78f, h * 0.82f, w, h * 0.46f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(hill2, color = forest.copy(alpha = 0.52f))
                    drawCircle(Color.White.copy(alpha = 0.85f), 2.5.dp.toPx(), Offset(w * 0.68f, h * 0.24f))
                    drawCircle(Color.White.copy(alpha = 0.7f), 2.dp.toPx(), Offset(w * 0.82f, h * 0.16f))
                }

                KizakuIllustrationKind.APPEARANCE_PHONE -> {
                    // Phone silhouette with diagonal split + scalloped album blob
                    val cardW = w * 0.68f
                    val cardH = h * 0.96f
                    val left = (w - cardW) * 0.55f
                    drawRoundRect(
                        color = chipWhite,
                        topLeft = Offset(left, h * 0.04f),
                        size = Size(cardW, cardH),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    )
                    val darkSplit = Path().apply {
                        moveTo(left + cardW * 0.72f, h * 0.04f)
                        lineTo(left + cardW, h * 0.04f)
                        lineTo(left + cardW, h * 0.98f)
                        lineTo(left + cardW * 0.45f, h * 0.98f)
                        close()
                    }
                    drawPath(darkSplit, color = deep.copy(alpha = 0.88f))
                    drawRoundRect(
                        color = softSage,
                        topLeft = Offset(left + 6.dp.toPx(), h * 0.16f),
                        size = Size(cardW - 12.dp.toPx(), cardH * 0.58f),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                    drawScallop(
                        center = Offset(left + cardW * 0.52f, h * 0.46f),
                        radius = min(cardW, cardH) * 0.30f,
                        color = forest,
                        lobes = 9
                    )
                    drawCircle(mintPop, min(cardW, cardH) * 0.13f, Offset(left + cardW * 0.34f, h * 0.60f))
                    drawScallop(
                        center = Offset(left + cardW * 0.80f, h * 0.72f),
                        radius = 11.dp.toPx(),
                        color = sage,
                        lobes = 8
                    )
                }

                KizakuIllustrationKind.LAYOUT_GRID -> {
                    val gx = w * 0.12f
                    val gy = h * 0.08f
                    val gw = w * 0.76f
                    val gh = h * 0.92f
                    drawRoundRect(chipWhite, Offset(gx, gy), Size(gw, gh), CornerRadius(12.dp.toPx(), 12.dp.toPx()))
                    val cell = (gw - 18.dp.toPx()) / 2f
                    val colors = listOf(forest.copy(0.65f), forest, sage, deep.copy(0.8f))
                    var idx = 0
                    for (r in 0..1) {
                        for (c in 0..1) {
                            val cx = gx + 6.dp.toPx() + c * (cell + 6.dp.toPx())
                            val cy = gy + 10.dp.toPx() + r * (cell + 6.dp.toPx())
                            drawRoundRect(softSage, Offset(cx, cy), Size(cell, cell), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                            drawScallop(Offset(cx + cell / 2f, cy + cell / 2f), cell * 0.36f, colors[idx], lobes = 7 + idx)
                            idx++
                        }
                    }
                }

                KizakuIllustrationKind.PLAYER_ART -> {
                    val s = min(w, h) * 0.88f
                    val lx = (w - s) / 2f
                    drawRoundRect(softSage, Offset(lx, h * 0.06f), Size(s, s), CornerRadius(14.dp.toPx(), 14.dp.toPx()))
                    drawScallop(Offset(lx + s * 0.56f, h * 0.48f), s * 0.36f, forest, lobes = 8)
                    drawCircle(mintPop.copy(alpha = 0.85f), s * 0.18f, Offset(lx + s * 0.28f, h * 0.72f))
                }

                KizakuIllustrationKind.PLAYBACK_WAVEFORM -> {
                    val base = listOf(0.28f, 0.52f, 0.78f, 0.44f, 0.90f, 0.36f, 0.98f, 0.48f, 0.82f, 0.54f, 0.36f, 0.68f, 0.30f)
                    val gap = w / base.size
                    base.forEachIndexed { i, frac ->
                        val pulse = if (animated) 0.86f + 0.14f * sin(phase + i * 0.55f) else 1f
                        val bh = (h * 0.84f * frac * pulse).coerceAtLeast(8.dp.toPx())
                        drawRoundRect(
                            color = if (i == 6) deep else forest.copy(alpha = 0.80f),
                            topLeft = Offset(i * gap + gap * 0.24f, (h - bh) / 2f),
                            size = Size((gap * 0.46f).coerceAtLeast(3.dp.toPx()), bh),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                    // Scrub pin at center
                    val cx = w * 0.5f
                    drawLine(deep, Offset(cx, h * 0.06f), Offset(cx, h * 0.94f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(deep, 3.5.dp.toPx(), Offset(cx, h * 0.06f))
                }

                KizakuIllustrationKind.EQUALIZER_BARS -> {
                    val base = listOf(0.45f, 0.82f, 0.62f, 0.35f, 0.92f, 0.52f, 0.74f, 0.40f, 0.66f)
                    val gap = w / base.size
                    base.forEachIndexed { i, frac ->
                        val pulse = if (animated) 0.85f + 0.15f * sin(phase + i * 0.7f) else 1f
                        val bh = h * 0.74f * frac * pulse
                        drawRoundRect(
                            color = sage.copy(alpha = 0.65f),
                            topLeft = Offset(i * gap + gap * 0.18f, h * 0.18f),
                            size = Size(gap * 0.56f, h * 0.76f),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                        drawRoundRect(
                            color = forest,
                            topLeft = Offset(i * gap + gap * 0.18f, h * 0.94f - bh),
                            size = Size(gap * 0.56f, bh),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }

                KizakuIllustrationKind.LYRICS_LINES -> {
                    val bars = listOf(0.76f to forest, 0.56f to sage, 0.84f to sage, 0.44f to mintPop)
                    bars.forEachIndexed { i, (frac, c) ->
                        drawRoundRect(
                            color = c,
                            topLeft = Offset(w * 0.08f, h * (0.20f + i * 0.19f)),
                            size = Size(w * 0.80f * frac, 5.5.dp.toPx()),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                    drawRoundRect(chipWhite, Offset(w * 0.76f, h * 0.06f), Size(20.dp.toPx(), 16.dp.toPx()), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                }

                KizakuIllustrationKind.DEVICES_WIREFRAME -> {
                    // Tablet left + phone right
                    drawRoundRect(chipWhite, Offset(w * 0.04f, h * 0.20f), Size(w * 0.54f, h * 0.62f), CornerRadius(10.dp.toPx(), 10.dp.toPx()))
                    drawRoundRect(sage, Offset(w * 0.10f, h * 0.30f), Size(w * 0.18f, h * 0.40f), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                    drawRoundRect(forest.copy(0.6f), Offset(w * 0.32f, h * 0.38f), Size(w * 0.20f, 5.dp.toPx()), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
                    drawRoundRect(sage, Offset(w * 0.32f, h * 0.52f), Size(w * 0.14f, 4.dp.toPx()), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
                    drawRoundRect(chipWhite, Offset(w * 0.64f, h * 0.12f), Size(w * 0.30f, h * 0.76f), CornerRadius(10.dp.toPx(), 10.dp.toPx()))
                    drawRoundRect(forest, Offset(w * 0.69f, h * 0.22f), Size(w * 0.20f, h * 0.32f), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                    drawRoundRect(deep, Offset(w * 0.69f, h * 0.64f), Size(w * 0.20f, 4.dp.toPx()), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
                }

                KizakuIllustrationKind.PODCASTS_STACK -> {
                    drawRoundRect(deep, Offset(w * 0.08f, h * 0.22f), Size(w * 0.36f, h * 0.58f), CornerRadius(10.dp.toPx(), 10.dp.toPx()))
                    drawScallop(Offset(w * 0.26f, h * 0.50f), min(w, h) * 0.20f, sage, lobes = 7)
                    drawRoundRect(sage, Offset(w * 0.30f, h * 0.14f), Size(w * 0.42f, h * 0.70f), CornerRadius(12.dp.toPx(), 12.dp.toPx()))
                    drawScallop(Offset(w * 0.51f, h * 0.48f), min(w, h) * 0.28f, forest, lobes = 9)
                    drawRoundRect(mintPop, Offset(w * 0.62f, h * 0.24f), Size(w * 0.30f, h * 0.56f), CornerRadius(10.dp.toPx(), 10.dp.toPx()))
                    drawScallop(Offset(w * 0.62f, h * 0.72f), 11.dp.toPx(), forest, lobes = 8)
                }

                KizakuIllustrationKind.DOWNLOADS_STACK -> {
                    val mainS = min(w * 0.58f, h * 0.88f)
                    drawRoundRect(softSage, Offset(w * 0.06f, (h - mainS) / 2f), Size(mainS, mainS), CornerRadius(12.dp.toPx(), 12.dp.toPx()))
                    drawScallop(Offset(w * 0.06f + mainS * 0.54f, h * 0.50f), mainS * 0.34f, sage, lobes = 9)
                    drawCircle(mintPop, mainS * 0.16f, Offset(w * 0.06f + mainS * 0.28f, h * 0.72f))
                    val mini = mainS * 0.44f
                    drawRoundRect(sage.copy(0.6f), Offset(w * 0.66f, h * 0.08f), Size(mini, mini), CornerRadius(8.dp.toPx(), 8.dp.toPx()))
                    drawRoundRect(forest.copy(0.8f), Offset(w * 0.66f, h * 0.52f), Size(mini, mini), CornerRadius(8.dp.toPx(), 8.dp.toPx()))
                }

                KizakuIllustrationKind.FILES_PILL -> {
                    drawRoundRect(chipWhite, Offset(w * 0.04f, h * 0.18f), Size(w * 0.46f, 22.dp.toPx()), CornerRadius(8.dp.toPx(), 8.dp.toPx()))
                    drawRoundRect(forest, Offset(w * 0.10f, h * 0.30f), Size(10.dp.toPx(), 7.dp.toPx()), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
                    drawRoundRect(forest, Offset(w * 0.12f, h * 0.56f), Size(w * 0.84f, 24.dp.toPx()), CornerRadius(12.dp.toPx(), 12.dp.toPx()))
                    drawRoundRect(chipWhite.copy(0.8f), Offset(w * 0.26f, h * 0.68f), Size(w * 0.54f, 4.dp.toPx()), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
                }

                KizakuIllustrationKind.EXTENSIONS_BADGES -> {
                    drawScallop(Offset(w * 0.36f, h * 0.52f), min(w, h) * 0.36f, forest, lobes = 8)
                    drawScallop(Offset(w * 0.74f, h * 0.48f), min(w, h) * 0.24f, chipWhite, lobes = 10)
                    drawCircle(mintPop.copy(alpha = 0.7f), min(w, h) * 0.12f, Offset(w * 0.28f, h * 0.28f))
                }

                KizakuIllustrationKind.GENERAL_NAV_PILL -> {
                    val py = h * 0.24f
                    val ph = h * 0.54f
                    drawRoundRect(chipWhite, Offset(w * 0.04f, py), Size(w * 0.92f, ph), CornerRadius(ph / 2f, ph / 2f))
                    drawCircle(forest, ph * 0.38f, Offset(w * 0.20f, py + ph / 2f))
                    listOf(0.40f, 0.56f, 0.72f, 0.86f).forEach { xf ->
                        drawCircle(sage, 4.5.dp.toPx(), Offset(w * xf, py + ph / 2f))
                    }
                }

                KizakuIllustrationKind.STORAGE_SEAL -> {
                    drawScallop(Offset(w * 0.5f, h * 0.5f), min(w, h) * 0.42f, forest, lobes = 10)
                    drawCircle(sage, 3.5.dp.toPx(), Offset(w * 0.14f, h * 0.34f))
                    drawCircle(forest, 4.5.dp.toPx(), Offset(w * 0.86f, h * 0.26f))
                    // Minimalist note icon inside
                    drawCircle(chipWhite, 6.dp.toPx(), Offset(w * 0.46f, h * 0.60f))
                    drawLine(chipWhite, Offset(w * 0.50f, h * 0.60f), Offset(w * 0.50f, h * 0.36f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(chipWhite, Offset(w * 0.50f, h * 0.36f), Offset(w * 0.59f, h * 0.41f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }

                KizakuIllustrationKind.BACKUP_SEAL -> {
                    drawScallop(Offset(w * 0.5f, h * 0.5f), min(w, h) * 0.42f, chipWhite, lobes = 10)
                    drawCircle(forest, 10.dp.toPx(), Offset(w * 0.44f, h * 0.54f))
                    drawCircle(forest, 12.dp.toPx(), Offset(w * 0.52f, h * 0.47f))
                    drawCircle(forest, 8.dp.toPx(), Offset(w * 0.60f, h * 0.56f))
                    drawRoundRect(forest, Offset(w * 0.38f, h * 0.52f), Size(w * 0.26f, 12.dp.toPx()), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                    drawLine(chipWhite, Offset(w * 0.50f, h * 0.58f), Offset(w * 0.50f, h * 0.46f), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                }

                KizakuIllustrationKind.ACCOUNTS_BADGES -> {
                    drawScallop(Offset(w * 0.30f, h * 0.50f), min(w, h) * 0.34f, forest, lobes = 9)
                    drawCircle(mintPop, 8.dp.toPx(), Offset(w * 0.20f, h * 0.68f))
                    listOf(
                        Offset(w * 0.66f, h * 0.30f),
                        Offset(w * 0.86f, h * 0.30f),
                        Offset(w * 0.66f, h * 0.68f),
                        Offset(w * 0.86f, h * 0.68f)
                    ).forEachIndexed { idx, pt ->
                        drawScallop(pt, 10.dp.toPx(), if (idx == 2) forest else chipWhite, lobes = 6 + (idx % 2) * 2)
                    }
                }

                KizakuIllustrationKind.ABOUT_SEAL -> {
                    drawScallop(Offset(w * 0.5f, h * 0.5f), min(w, h) * 0.42f, forest, lobes = 10)
                    drawLine(chipWhite, Offset(w * 0.5f, h * 0.34f), Offset(w * 0.5f, h * 0.62f), strokeWidth = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(chipWhite, Offset(w * 0.42f, h * 0.54f), Offset(w * 0.5f, h * 0.64f), strokeWidth = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(chipWhite, Offset(w * 0.58f, h * 0.54f), Offset(w * 0.5f, h * 0.64f), strokeWidth = 3.2.dp.toPx(), cap = StrokeCap.Round)
                }

                KizakuIllustrationKind.AI_CURATOR_VINYL -> {
                    rotate(degrees = if (animated) phase * 10f else 0f, pivot = Offset(w * 0.66f, h * 0.50f)) {
                        drawCircle(forest, min(w, h) * 0.34f, Offset(w * 0.66f, h * 0.50f))
                        drawCircle(sage, min(w, h) * 0.14f, Offset(w * 0.66f, h * 0.50f))
                        drawCircle(chipWhite, 4.dp.toPx(), Offset(w * 0.66f, h * 0.50f))
                    }
                    drawScallop(Offset(w * 0.28f, h * 0.32f), 9.dp.toPx(), sage, lobes = 4, depth = 0.28f)
                    drawScallop(Offset(w * 0.36f, h * 0.68f), 6.dp.toPx(), forest.copy(0.65f), lobes = 4, depth = 0.28f)
                }

                KizakuIllustrationKind.CLOUD_DEBRID -> {
                    drawCircle(sage, 16.dp.toPx(), Offset(w * 0.40f, h * 0.56f))
                    drawCircle(forest, 20.dp.toPx(), Offset(w * 0.54f, h * 0.46f))
                    drawCircle(sage, 14.dp.toPx(), Offset(w * 0.68f, h * 0.58f))
                    drawRoundRect(forest.copy(0.85f), Offset(w * 0.30f, h * 0.52f), Size(w * 0.46f, 18.dp.toPx()), CornerRadius(9.dp.toPx(), 9.dp.toPx()))
                }

                KizakuIllustrationKind.CONTENT_CATALOG -> {
                    for (r in 0..1) {
                        for (c in 0..2) {
                            drawRoundRect(
                                color = if ((r + c) % 2 == 0) forest.copy(0.75f) else sage,
                                topLeft = Offset(w * (0.08f + c * 0.30f), h * (0.14f + r * 0.40f)),
                                size = Size(w * 0.24f, h * 0.32f),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                    }
                }

                KizakuIllustrationKind.NET_SHIELD -> {
                    val shield = Path().apply {
                        moveTo(w * 0.5f, h * 0.12f)
                        lineTo(w * 0.80f, h * 0.26f)
                        lineTo(w * 0.74f, h * 0.66f)
                        lineTo(w * 0.5f, h * 0.88f)
                        lineTo(w * 0.26f, h * 0.66f)
                        lineTo(w * 0.20f, h * 0.26f)
                        close()
                    }
                    drawPath(shield, color = sage)
                    drawPath(shield, color = forest, style = Stroke(width = 2.5.dp.toPx()))
                    drawCircle(forest, 5.dp.toPx(), Offset(w * 0.5f, h * 0.46f))
                }

                KizakuIllustrationKind.APP_UI_STYLE -> {
                    drawRoundRect(chipWhite, Offset(w * 0.24f, h * 0.08f), Size(w * 0.58f, h * 0.84f), CornerRadius(12.dp.toPx(), 12.dp.toPx()))
                    drawRoundRect(forest, Offset(w * 0.30f, h * 0.20f), Size(w * 0.46f, h * 0.22f), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                    drawRoundRect(sage, Offset(w * 0.30f, h * 0.50f), Size(w * 0.22f, h * 0.24f), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                    drawRoundRect(mintPop, Offset(w * 0.56f, h * 0.50f), Size(w * 0.20f, h * 0.24f), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                    // Floating toggle pill
                    drawRoundRect(forest, Offset(w * 0.06f, h * 0.28f), Size(28.dp.toPx(), 14.dp.toPx()), CornerRadius(7.dp.toPx(), 7.dp.toPx()))
                    drawCircle(chipWhite, 5.dp.toPx(), Offset(w * 0.06f + 21.dp.toPx(), h * 0.28f + 7.dp.toPx()))
                }

                KizakuIllustrationKind.NAV_BAR_PREVIEW -> {
                    drawRoundRect(chipWhite, Offset(w * 0.06f, h * 0.10f), Size(w * 0.88f, h * 0.82f), CornerRadius(12.dp.toPx(), 12.dp.toPx()))
                    drawRoundRect(softSage, Offset(w * 0.12f, h * 0.62f), Size(w * 0.76f, h * 0.20f), CornerRadius(12.dp.toPx(), 12.dp.toPx()))
                    drawCircle(forest, 5.dp.toPx(), Offset(w * 0.26f, h * 0.72f))
                    listOf(0.42f, 0.58f, 0.74f).forEach { drawCircle(sage, 3.5.dp.toPx(), Offset(w * it, h * 0.72f)) }
                }

                KizakuIllustrationKind.CUSTOM_LOGO -> {
                    listOf(
                        Offset(w * 0.30f, h * 0.30f) to softSage,
                        Offset(w * 0.70f, h * 0.30f) to sage,
                        Offset(w * 0.30f, h * 0.70f) to forest.copy(0.75f),
                        Offset(w * 0.70f, h * 0.70f) to forest
                    ).forEachIndexed { idx, (pt, c) ->
                        drawScallop(pt, min(w, h) * 0.20f, c, lobes = 6 + idx)
                    }
                }

                KizakuIllustrationKind.GLASS_MOTION -> {
                    drawRoundRect(sage.copy(0.55f), Offset(w * 0.16f, h * 0.26f), Size(w * 0.44f, h * 0.48f), CornerRadius(10.dp.toPx(), 10.dp.toPx()))
                    drawRoundRect(chipWhite.copy(0.78f), Offset(w * 0.34f, h * 0.16f), Size(w * 0.48f, h * 0.56f), CornerRadius(10.dp.toPx(), 10.dp.toPx()))
                    drawRoundRect(forest.copy(0.28f), Offset(w * 0.34f, h * 0.16f), Size(w * 0.48f, h * 0.56f), CornerRadius(10.dp.toPx(), 10.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                }

                KizakuIllustrationKind.CHROMA_WAVE -> {
                    val path = Path().apply {
                        moveTo(0f, h * 0.65f)
                        cubicTo(w * 0.25f, h * (0.28f + 0.10f * sin(phase)), w * 0.55f, h * (0.85f - 0.10f * sin(phase)), w, h * 0.36f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(path, color = sage.copy(alpha = 0.7f))
                    drawCircle(forest, 4.dp.toPx(), Offset(w * 0.78f, h * 0.30f))
                }

                KizakuIllustrationKind.DOCK_FORGE -> {
                    drawRoundRect(sage, Offset(w * 0.14f, h * 0.24f), Size(w * 0.72f, h * 0.52f), CornerRadius(14.dp.toPx(), 14.dp.toPx()))
                    drawRoundRect(chipWhite, Offset(w * 0.08f, h * 0.42f), Size(w * 0.64f, h * 0.36f), CornerRadius(12.dp.toPx(), 12.dp.toPx()))
                    drawCircle(forest, 7.dp.toPx(), Offset(w * 0.22f, h * 0.60f))
                }

                KizakuIllustrationKind.POSTER_FRAMES -> {
                    drawRoundRect(softSage, Offset(w * 0.08f, h * 0.28f), Size(w * 0.22f, h * 0.44f), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                    drawRoundRect(forest.copy(0.85f), Offset(w * 0.34f, h * 0.16f), Size(w * 0.32f, h * 0.68f), CornerRadius(8.dp.toPx(), 8.dp.toPx()))
                    drawRoundRect(sage, Offset(w * 0.70f, h * 0.28f), Size(w * 0.22f, h * 0.44f), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                }

                KizakuIllustrationKind.DETAIL_STAGE -> {
                    drawRoundRect(chipWhite, Offset(w * 0.10f, h * 0.18f), Size(w * 0.80f, h * 0.64f), CornerRadius(10.dp.toPx(), 10.dp.toPx()))
                    drawScallop(Offset(w * 0.28f, h * 0.44f), 14.dp.toPx(), forest, lobes = 8)
                    drawRoundRect(sage, Offset(w * 0.48f, h * 0.34f), Size(w * 0.34f, 6.dp.toPx()), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
                    drawRoundRect(mintPop, Offset(w * 0.48f, h * 0.50f), Size(w * 0.22f, 5.dp.toPx()), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
                }

                KizakuIllustrationKind.LANGUAGE_GLOBE -> {
                    drawCircle(softSage, min(w, h) * 0.36f, Offset(w * 0.5f, h * 0.5f))
                    drawCircle(forest, min(w, h) * 0.36f, Offset(w * 0.5f, h * 0.5f), style = Stroke(2.dp.toPx()))
                    drawLine(forest, Offset(w * 0.16f, h * 0.5f), Offset(w * 0.84f, h * 0.5f), strokeWidth = 1.5.dp.toPx())
                    drawLine(forest, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.86f), strokeWidth = 1.5.dp.toPx())
                    drawRoundRect(chipWhite, Offset(w * 0.64f, h * 0.62f), Size(18.dp.toPx(), 12.dp.toPx()), CornerRadius(4.dp.toPx(), 4.dp.toPx()))
                }
            }
        }
    }
}
