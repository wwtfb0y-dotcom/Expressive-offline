@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.expressive.keyboard

import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlin.math.*

internal fun LayoutCoordinates.safePositionOf(child: LayoutCoordinates): Offset? {
    if (!isAttached || !child.isAttached) return null
    return try {
        localPositionOf(child, Offset.Zero)
    } catch (_: RuntimeException) {
        null
    }
}
@Stable
class CoordsHolder {
    var coords: LayoutCoordinates? = null
}

@Immutable
data class PopupState(
    val owner: Any,
    val anchorX: Float,
    val anchorTop: Float,
    val primary: String,
    val variants: List<String>,
    val selected: Int,
    val expanded: Boolean
)

/**
 * Где стоят варианты буквы: левый край ряда и шаг ячейки (в пикселях слоя клавиатуры). Одно и то же и для
 * рисования, и для выбора пальцем: раньше выбор шёл шагами 44dp от места касания, а ряд прижимался к краю экрана
 * ячейками по 50dp — у крайних клавиш («a», «p») часть вариантов была недосягаема.
 */
internal fun popupRow(n: Int, anchorX: Float, layerWidth: Float, density: Float): Pair<Float, Float> {
    val margin = 4f * density
    val slot = min(50f * density, (layerWidth - 2f * margin) / max(1, n))
    val width = n * slot
    val left = (anchorX - width / 2f).coerceIn(margin, max(margin, layerWidth - width - margin))
    return left to slot
}


internal fun hintFor(label: String, variants: List<String>): String? {
    if (variants.size <= 1) return null
    return variants.firstOrNull { it.length == 1 && it[0].isDigit() }
        ?: variants.firstOrNull { !it.equals(label, ignoreCase = true) }
}

/** Положение клавиши относительно фона клавиатуры — нужно стеклу, чтобы «видеть», что под ним. */
internal fun keyPosIn(holder: CoordsHolder, backdrop: Backdrop?): Offset? {
    val k = holder.coords ?: return null
    val r = backdrop?.coords ?: return null
    return r.safePositionOf(k)
}

/** Подпись из точек: содержимое рисуется в отдельный слой и остаётся только там, где точки сетки. */
internal fun Modifier.dotMatrix(cell: Dp = 2.3.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(PatternTiles.dotMask(cell.toPx()), blendMode = BlendMode.DstIn)
    }
internal fun Modifier.chipBackground(style: KeyStyle?, fallback: Color, shape: androidx.compose.ui.graphics.Shape): Modifier {
    val clipped = this.clip(shape)
    if (style == null) return clipped.background(fallback)
    if (style.material == SkinMaterial.NONE && style.fill == null) return clipped
    if (style.material == SkinMaterial.NEUMORPH) return clipped.composed {
        val cache = remember { SkinKeyCache() }
        drawBehind {
            val rect = Rect(Offset.Zero, size)
            val r = min(size.height / 2f, 22.dp.toPx())
            drawNeumorphChip(cache, rect, r, style.fill, fallback, style.shadowColor)
        }
    }
    return clipped.drawBehind {
        val rect = Rect(Offset.Zero, size)
        when {
            style.material == SkinMaterial.GLASS -> drawGlassChip(rect, min(size.height / 2f, 22.dp.toPx()), style.glass?.tint ?: style.fill?.primary)
            style.fill != null -> drawRect(style.fill.brush(rect))
            else -> drawRect(fallback)
        }
        val bw = style.borderWidth ?: 0f
        if (bw > 0f && style.border != null) {
            val r = min(size.height / 2f, 22.dp.toPx())
            drawRoundRect(style.border.brush(rect), cornerRadius = CornerRadius(r, r), style = Stroke(bw.dp.toPx()))
        }
    }
}

@Composable
internal fun CookieButton(
    spec: WavySpec,
    color: Color,
    size: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    outlineColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "cookieScale")
    val rot by animateFloatAsState(if (pressed) 25f else 0f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "cookieRot")
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .wavyBackground(spec, color) { rot }
            .then(
                if (outlineColor != null) Modifier.drawWithCache {
                    val path = buildWavyPath(spec, this.size.width / 2f, this.size.height / 2f, min(this.size.width, this.size.height) / 2f)
                    onDrawBehind {
                        rotate(rot, center) {
                            drawPath(path, outlineColor, style = Stroke(1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                } else Modifier
            )
            .combinedClickable(interactionSource = interaction, indication = null, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}
/** Круглая кнопка строки подсказок в стиле оформления: стекло, контур, неоморфизм или просто значок. */
@Composable
internal fun SkinButton(
    style: KeyStyle,
    palette: KeyPalette,
    size: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    spec: WavySpec = WavySpec.Circle,
    showBorder: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val down by interaction.collectIsPressedAsState()
    val p by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "skinButton")
    val holder = remember { CoordsHolder() }
    val cache = remember { SkinKeyCache() }
    val backdrop = LocalBackdrop.current
    val useWavy = spec.profile != ShapeProfile.CIRCLE &&
        (style.shape == null || style.shape == SkinShape.PILL || style.shape == SkinShape.WAVY)
    val st = remember(style, useWavy) {
        style.copy(shape = if (useWavy) SkinShape.WAVY else (style.shape ?: SkinShape.PILL))
    }
    val base = remember(palette) { KeyColors(palette.func, palette.onFunc, palette.accentSoft, palette.onAccentSoft) }
    val darkCanvas = palette.background.luminance() < 0.4f
    val outline = remember(showBorder, st.material, palette) {
        if (!showBorder) null
        else if (st.material == SkinMaterial.GLASS) glassOutline(palette.background)
        else palette.outline
    }
    Box(
        modifier = Modifier
            .size(size)
            .onGloballyPositioned { holder.coords = it }
            .graphicsLayer {
                val s = 1f - 0.08f * p
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                val r = this.size.minDimension / 2f
                drawSkinKey(
                    st, base, p, r, r, cache, backdrop,
                    canvasDark = darkCanvas,
                    userOutline = outline,
                    wavySpecOverride = if (useWavy) spec else null
                ) { keyPosIn(holder, backdrop) }
            }
            .combinedClickable(interactionSource = interaction, indication = null, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}
@Composable
internal fun BoxScope.PopupBubbles(
    s: PopupState, palette: KeyPalette, font: FontFamily, spec: WavySpec, animStyle: String = "POP", speed: Float = 1f,
    measurer: TextMeasurer = rememberTextMeasurer(),
    popupStyle: String = "SHAPE",
) {
    val skinPopup = LocalSkin.current?.popup
    val glass = skinPopup?.material == SkinMaterial.GLASS
    val neonPanel = skinPopup?.material == SkinMaterial.OUTLINE
    val neumorphPanel = skinPopup?.material == SkinMaterial.NEUMORPH
    val solidPanel = skinPopup?.material == SkinMaterial.SOLID
    val popupFill = skinPopup?.fill?.primary ?: if (glass) Color.White.copy(alpha = 0.25f) else palette.accentSoft
    val selFill = skinPopup?.pressedFill?.primary ?: palette.accent
    val baseText = skinPopup?.text ?: palette.onAccentSoft
    val selText = skinPopup?.pressedText ?: palette.onAccent
    val darkPopup = baseText.luminance() > 0.5f
    // The blurred app or keyboard underneath may have the opposite brightness.
    val baseFill = if (glass) popupFill.copy(alpha = max(popupFill.alpha, 0.82f)) else popupFill
    val useCustomShape = popupStyle == "SHAPE" && (
        spec.profile == ShapeProfile.SINE ||
            spec.profile == ShapeProfile.LOBES ||
            (spec.profile == ShapeProfile.FIXED && spec.preset in ExpressiveShapePreset.decorative)
    )
    // без волнистых форм всплывающая буква — скруглённый прямоугольник, как в M3
    val boxRadius = when {
        popupStyle == "BOX" -> 8f
        popupStyle == "PANEL" -> skinPopup?.radius ?: 14f
        popupStyle == "CIRCLE" -> null
        useCustomShape -> null
        skinPopup?.radius != null -> skinPopup.radius
        spec.profile == ShapeProfile.CIRCLE -> 16f
        // полукруг, стрелка и т.п. для буквы не годятся
        spec.profile == ShapeProfile.FIXED && spec.preset !in ExpressiveShapePreset.decorative -> 16f
        else -> null
    }
    val shapeSpec = if (popupStyle == "CIRCLE") WavySpec.Circle else spec
    // одна панель со всеми символами (Gboard, Liquid Glass, Неон, Неоморфизм, Nothing) вместо отдельной фигуры на каждый;
    // если выбрана выразительная форма кнопок в режиме SHAPE — показываем её на всплывающих фигурах
    val panel = popupStyle == "PANEL" || (popupStyle == "SHAPE" && !useCustomShape && (glass || neonPanel || neumorphPanel || solidPanel))
    val popupBorder = skinPopup?.border?.primary
    val popupBorderW = skinPopup?.borderWidth ?: 1.2f
    val popupGlow = skinPopup?.glow?.takeIf { it.alpha > 0.01f }
    val popupShadowCol = skinPopup?.shadowColor ?: if (darkPopup) Color(0xD912151B) else Color(0x99A5AEBE)
    val style = remember(font, glass, skinPopup?.fontWeight) {
        TextStyle(
            fontFamily = font,
            fontWeight = skinPopup?.fontWeight?.let { FontWeight(it) } ?: if (glass) FontWeight.Normal else FontWeight.ExtraBold,
            fontSize = 24.sp
        )
    }
    val items = if (s.expanded) s.variants else listOf(s.primary)
    val layouts = remember(items, style) { items.map { measurer.measure(AnnotatedString(it), style = style) } }
    val selPos by animateFloatAsState(
        if (s.expanded) s.selected.toFloat() else 0f,
        spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "popupSel"
    )
    // появление: пружина, из точки, выезд снизу, проявление или сразу
    val appear = remember { Animatable(if (animStyle == "NONE") 1f else if (animStyle == "ZOOM") 0.1f else if (animStyle == "POP") 0.5f else 0f) }
    LaunchedEffect(Unit) {
        val k = speed * speed
        when (animStyle) {
            "NONE" -> Unit
            "ZOOM" -> appear.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 1300f * k))
            "SLIDE", "FADE" -> appear.animateTo(1f, spring(dampingRatio = 1f, stiffness = 1600f * k))
            else -> appear.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 1500f * k))
        }
    }
    val path = remember { Path() }
    val selPath = remember { Path() }
    val popupCache = remember { SkinKeyCache() }
    val selCache = remember { SkinKeyCache() }
    val densityObj = LocalDensity.current
    BoxWithConstraints(
        Modifier.matchParentSize()
            .graphicsLayer {
            when (animStyle) {
                "SLIDE" -> {
                    translationY = (1f - appear.value) * 14.dp.toPx()
                    alpha = appear.value.coerceIn(0f, 1f)
                }
                "FADE" -> alpha = appear.value.coerceIn(0f, 1f)
            }
        }
    ) {
        val layerW = constraints.maxWidth.toFloat()
        val dens = densityObj.density
        val n = layouts.size
        val (rowLeft, slot) = popupRow(n, s.anchorX, layerW, dens)
        val fit = (slot / (50f * dens)).coerceAtMost(1f)
        val baseR = 22f * dens * fit
        val selR = 29f * dens * fit
        val margin = 4f * dens
        val width = if (n == 1) selR * 2f else n * slot
        val left = if (n == 1) (s.anchorX - width / 2f).coerceIn(margin, max(margin, layerW - width - margin)) else rowLeft
        val baseCy = max(s.anchorTop - 4f * dens - selR, selR + margin)
        val panelH = if (glass) min(selR * 2f, 54f * dens) else selR * 2f
        val panelTop = baseCy - panelH / 2f
        val panelRr = ((boxRadius ?: 14f) * dens).coerceAtMost(panelH / 2f)

        Canvas(Modifier.matchParentSize()) {
            val ring = 2.5.dp.toPx()
            val emph = { i: Int -> if (n == 1) 1f else (1f - abs(i - selPos)).coerceIn(0f, 1f) }
            val sc = if (animStyle == "SLIDE" || animStyle == "FADE") 1f else appear.value
            if (panel && n > 1) {
                val panelRect = Rect(left, panelTop, left + width, panelTop + panelH)
                path.reset()
                path.addRoundRect(RoundRect(panelRect, CornerRadius(panelRr, panelRr)))
                if (neumorphPanel) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val lightCol = if (darkPopup) Color(0x884A5366) else Color(0xE8FFFFFF)
                        drawIntoCanvas { cv ->
                            val nc = cv.nativeCanvas
                            val ap = path.asAndroidPath()
                            nc.save()
                            nc.clipOutPath(ap)
                            popupCache.paint.style = AndroidPaint.Style.FILL
                            popupCache.paint.shader = null
                            popupCache.paint.color = AndroidColor.BLACK
                            popupCache.paint.setShadowLayer(10.dp.toPx(), 4.dp.toPx(), 5.dp.toPx(), popupShadowCol.toArgb())
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.setShadowLayer(8.dp.toPx(), -3.dp.toPx(), -3.dp.toPx(), lightCol.toArgb())
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.clearShadowLayer()
                            nc.restore()
                        }
                    }
                    drawPath(path, baseFill)
                    clipPath(path) {
                        drawPath(
                            path,
                            Brush.linearGradient(
                                0f to (if (darkPopup) Color(0xFF5C667B).copy(alpha = 0.36f) else Color.White.copy(alpha = 0.85f)),
                                0.5f to Color.Transparent,
                                1f to (if (darkPopup) Color(0xFF0E1117).copy(alpha = 0.45f) else Color(0xFF9EA8B8).copy(alpha = 0.35f)),
                                start = panelRect.topLeft, end = panelRect.bottomRight
                            ),
                            style = Stroke(1.5.dp.toPx())
                        )
                    }
                } else if (neonPanel) {
                    if (popupGlow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        drawIntoCanvas { cv ->
                            val nc = cv.nativeCanvas
                            val ap = path.asAndroidPath()
                            nc.save()
                            nc.clipOutPath(ap)
                            popupCache.paint.style = AndroidPaint.Style.FILL
                            popupCache.paint.shader = null
                            popupCache.paint.color = AndroidColor.BLACK
                            popupCache.paint.setShadowLayer(12.dp.toPx(), 0f, 0f, popupGlow.toArgb())
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.clearShadowLayer()
                            nc.restore()
                        }
                    }
                    drawPath(path, baseFill)
                    if (popupBorder != null && popupBorderW > 0.001f) drawPath(path, popupBorder, style = Stroke(popupBorderW.dp.toPx()))
                } else if (solidPanel) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        drawIntoCanvas { cv ->
                            val nc = cv.nativeCanvas
                            val ap = path.asAndroidPath()
                            nc.save()
                            nc.clipOutPath(ap)
                            popupCache.paint.style = AndroidPaint.Style.FILL
                            popupCache.paint.shader = null
                            popupCache.paint.color = AndroidColor.BLACK
                            popupCache.paint.setShadowLayer(
                                8.dp.toPx(), 0f, 3.dp.toPx(),
                                Color.Black.copy(alpha = if (darkPopup) 0.55f else 0.16f).toArgb()
                            )
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.clearShadowLayer()
                            nc.restore()
                        }
                    }
                    drawPath(path, baseFill)
                    if (popupBorder != null && popupBorderW > 0.001f) drawPath(path, popupBorder, style = Stroke(popupBorderW.dp.toPx()))
                } else if (!glass) {
                    drawPath(path, palette.background, style = Stroke(ring * 2f))
                    translate(top = 1.5.dp.toPx()) { drawPath(path, Color.Black.copy(alpha = 0.18f)) }
                    drawPath(path, baseFill)
                    if (popupBorder != null && popupBorderW > 0.001f) drawPath(path, popupBorder, style = Stroke(popupBorderW.dp.toPx()))
                } else {
                    // мягкая тень под стеклянной капсулой
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        drawIntoCanvas { cv ->
                            val nc = cv.nativeCanvas
                            val ap = path.asAndroidPath()
                            nc.save()
                            nc.clipOutPath(ap)
                            popupCache.paint.style = AndroidPaint.Style.FILL
                            popupCache.paint.shader = null
                            popupCache.paint.color = AndroidColor.BLACK
                            popupCache.paint.setShadowLayer(
                                10.dp.toPx(), 0f, 3.dp.toPx(),
                                Color.Black.copy(alpha = if (darkPopup) 0.36f else 0.12f).toArgb()
                            )
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.clearShadowLayer()
                            nc.restore()
                        }
                    }
                    drawPath(path, baseFill)
                    drawGlassInnerTopShadow(popupCache, panelRect, panelRr, 0.55f, darkPopup, path)
                    drawGlassRim(popupCache, panelRect, 0.35f, darkPopup, path)
                }
                // выбранная ячейка — матовая капсула, плавно переезжающая за пальцем
                val inset = if (neonPanel || neumorphPanel || solidPanel) 4.dp.toPx() else 3.dp.toPx()
                val sx = left + slot * selPos
                val selRect = Rect(sx + inset, panelTop + inset, sx + slot - inset, panelTop + panelH - inset)
                val selRr = (panelRr - inset).coerceAtLeast(4.dp.toPx())
                selPath.reset()
                selPath.addRoundRect(RoundRect(selRect, CornerRadius(selRr, selRr)))
                drawPath(selPath, selFill)
                if (neonPanel && popupBorder != null) {
                    drawPath(selPath, popupBorder.copy(alpha = 0.9f), style = Stroke(1.dp.toPx()))
                } else if (glass) {
                    drawGlassInnerTopShadow(selCache, selRect, selRr, 0.55f, darkPopup, selPath)
                    drawGlassRim(selCache, selRect, 0.3f, darkPopup, selPath)
                }
                for (i in 0 until n) {
                    val e = emph(i)
                    val cx = left + slot * (i + 0.5f)
                    val lay = layouts[i]
                    scale(scale = (fit * 0.85f).coerceAtMost(1f), pivot = Offset(cx, baseCy)) {
                        drawText(lay, color = lerp(baseText, selText, e), topLeft = Offset(cx - lay.size.width / 2f, baseCy - lay.size.height / 2f))
                    }
                }
                return@Canvas
            }
            for (i in (0 until n).sortedBy { emph(it) }) {
                val e = emph(i)
                val r = lerpF(baseR, selR, e) * sc
                val cx = if (n == 1) left + width / 2f else left + slot * (i + 0.5f)
                val cy = baseCy - e * 4.dp.toPx()
                val pillRect = Rect(cx - r * 0.78f, cy - r * 0.92f, cx + r * 0.78f, cy + r * 0.92f)
                val pillRr = min((boxRadius ?: 14f).dp.toPx(), pillRect.width / 2f)
                if (boxRadius != null) {
                    path.reset()
                    path.addRoundRect(RoundRect(pillRect, CornerRadius(pillRr, pillRr)))
                } else buildWavyPath(shapeSpec, cx, cy, r, path)
                if (neumorphPanel) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val lightCol = if (darkPopup) Color(0x884A5366) else Color(0xE8FFFFFF)
                        drawIntoCanvas { cv ->
                            val nc = cv.nativeCanvas
                            val ap = path.asAndroidPath()
                            nc.save()
                            nc.clipOutPath(ap)
                            popupCache.paint.style = AndroidPaint.Style.FILL
                            popupCache.paint.shader = null
                            popupCache.paint.color = AndroidColor.BLACK
                            popupCache.paint.setShadowLayer(8.dp.toPx(), 3.dp.toPx(), 4.dp.toPx(), popupShadowCol.toArgb())
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.setShadowLayer(7.dp.toPx(), -2.5.dp.toPx(), -2.5.dp.toPx(), lightCol.toArgb())
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.clearShadowLayer()
                            nc.restore()
                        }
                    }
                    drawPath(path, baseFill)
                    clipPath(path) {
                        drawPath(
                            path,
                            Brush.linearGradient(
                                0f to (if (darkPopup) Color(0xFF5C667B).copy(alpha = 0.36f) else Color.White.copy(alpha = 0.85f)),
                                0.5f to Color.Transparent,
                                1f to (if (darkPopup) Color(0xFF0E1117).copy(alpha = 0.45f) else Color(0xFF9EA8B8).copy(alpha = 0.35f)),
                                start = pillRect.topLeft, end = pillRect.bottomRight
                            ),
                            style = Stroke(1.4.dp.toPx())
                        )
                    }
                } else if (neonPanel) {
                    if (popupGlow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        drawIntoCanvas { cv ->
                            val nc = cv.nativeCanvas
                            val ap = path.asAndroidPath()
                            nc.save()
                            nc.clipOutPath(ap)
                            popupCache.paint.style = AndroidPaint.Style.FILL
                            popupCache.paint.shader = null
                            popupCache.paint.color = AndroidColor.BLACK
                            popupCache.paint.setShadowLayer(12.dp.toPx(), 0f, 0f, popupGlow.toArgb())
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.clearShadowLayer()
                            nc.restore()
                        }
                    }
                    drawPath(path, lerp(baseFill, selFill, e))
                    if (popupBorder != null) drawPath(path, popupBorder, style = Stroke(popupBorderW.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else if (solidPanel) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        drawIntoCanvas { cv ->
                            val nc = cv.nativeCanvas
                            val ap = path.asAndroidPath()
                            nc.save()
                            nc.clipOutPath(ap)
                            popupCache.paint.style = AndroidPaint.Style.FILL
                            popupCache.paint.shader = null
                            popupCache.paint.color = AndroidColor.BLACK
                            popupCache.paint.setShadowLayer(
                                7.dp.toPx(), 0f, 2.5.dp.toPx(),
                                Color.Black.copy(alpha = if (darkPopup) 0.55f else 0.16f).toArgb()
                            )
                            nc.drawPath(ap, popupCache.paint)
                            popupCache.paint.clearShadowLayer()
                            nc.restore()
                        }
                    }
                    drawPath(path, baseFill)
                    if (popupBorder != null) drawPath(path, popupBorder, style = Stroke(popupBorderW.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else if (!glass) {
                    drawPath(path, palette.background, style = Stroke(ring * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    if (boxRadius != null) {
                        // мягкая тень под прямоугольной подсказкой
                        translate(top = 1.5.dp.toPx()) { drawPath(path, Color.Black.copy(alpha = 0.18f)) }
                    }
                    drawPath(path, lerp(baseFill, selFill, e))
                    if (popupBorder != null) drawPath(path, popupBorder, style = Stroke(popupBorderW.dp.toPx()))
                } else {
                    drawPath(path, lerp(baseFill, selFill, e))
                    drawGlassInnerTopShadow(popupCache, pillRect, pillRr, 0.55f, darkPopup, path)
                    drawGlassRim(popupCache, pillRect, 0.30f, darkPopup, path)
                }
                val lay = layouts[i]
                scale(scale = r / selR, pivot = Offset(cx, cy)) {
                    drawText(
                        lay,
                        color = if ((neumorphPanel || solidPanel) && n == 1) baseText else lerp(baseText, selText, e),
                        topLeft = Offset(cx - lay.size.width / 2f, cy - lay.size.height / 2f)
                    )
                }
            }
        }
    }
}
