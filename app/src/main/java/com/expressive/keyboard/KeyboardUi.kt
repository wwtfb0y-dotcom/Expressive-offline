package com.expressive.keyboard

import android.view.inputmethod.EditorInfo
import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
internal fun OfflineKeyboard(settings: KeyboardSettings, russian: Boolean, shift: ShiftState, page: Int,
                             numeric: Boolean, phone: Boolean, emoji: Boolean, suggestions: List<String>,
                             enter: Int, preview: Boolean, press: (KeyModel, String) -> Unit, pick: (String) -> Unit,
                             edit: (Int) -> Unit, openSettings: () -> Unit,
                             cursor: (Int) -> Unit, sample: Boolean = false, photoRevision: Int = 0) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val skin = remember(settings.design, scheme) { builtInSkin(context, settings.design)?.forMode(scheme.surface.luminance() < 0.4f) }
    val palette = remember(scheme, settings, skin) {
        val themed = skin?.applyColors(settings) ?: settings
        val effective = themed.copy(
            colorBackground = settings.colorBackground.takeUnless { it == 0 } ?: themed.colorBackground,
            colorKey = settings.colorKey.takeUnless { it == 0 } ?: themed.colorKey,
            colorKeyText = settings.colorKeyText.takeUnless { it == 0 } ?: themed.colorKeyText,
            colorFunc = settings.colorFunc.takeUnless { it == 0 } ?: themed.colorFunc,
            colorFuncText = if (settings.colorFunc != 0) 0 else themed.colorFuncText,
            keyOpacity = skin?.keyAlpha ?: 1f
        )
        buildKeyPalette(scheme, effective)
    }
    val photo by produceState<ImageBitmap?>(null, photoRevision) {
        value = withContext(Dispatchers.IO) { runCatching { LocalFiles(context).loadBackground() }.getOrNull() }
    }
    val backgroundSkin = remember(skin, settings.colorBackground) {
        if (settings.colorBackground == 0) skin else skin?.copy(background = null, orbs = emptyList(), grain = null)
    }
    var tools by remember { mutableStateOf(false) }
    val rows = remember(numeric, phone, russian, page) {
        if (numeric) KeyboardLayouts.numberPad(phone) else KeyboardLayouts.rows(russian, page)
    }
    val spec = WavySpec.of(settings.shape)
    val backdrop = remember(skin) { Backdrop() }
    val popup = remember { mutableStateOf<PopupState?>(null) }
    val landscape = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val gap = settings.gap?.dp ?: if (landscape) 4.dp else 8.dp
    val keyHeight = (if (landscape) 36.dp else 54.dp) * settings.heightScale
    val headerHeight = if (landscape) 40.dp else 48.dp
    val density = LocalDensity.current
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(backgroundSkin, palette.background, bounds, density, photo) {
        if (backgroundSkin?.usesGlass == true && bounds != IntSize.Zero) {
            // Only the background layer is sampled. The editor and key layers are never captured.
            val rendered = withContext(Dispatchers.Default) {
                renderBackdrop(bounds.width, bounds.height, density, backgroundSkin, palette.background, photo, PhotoFrame(), 0f)
            }
            backdrop.scale = rendered.second
            backdrop.bitmap = rendered.first
        }
    }
    CompositionLocalProvider(LocalSkin provides skin, LocalBackdrop provides backdrop) {
        val corner = (skin?.corner ?: 24f).dp
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = corner, topEnd = corner))
            .onGloballyPositioned { backdrop.coords = it; bounds = it.size }
            .background(palette.background)
            .drawBehind {
                backgroundSkin?.let { drawSkinBackground(it, size) }
                photo?.let { drawKeyboardPhoto(it, size, PhotoFrame()) }
            }) {
            Column(Modifier.fillMaxWidth().then(if (sample) Modifier else Modifier.navigationBarsPadding()).padding(horizontal = 6.dp, vertical = gap),
                verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(Modifier.fillMaxWidth().height(headerHeight).padding(horizontal = (gap - 3.dp).coerceAtLeast(0.dp)),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val buttonSize = headerHeight - 6.dp
                    val menu = { if (!sample) tools = !tools }
                    val buttonStyle = skin?.buttons
                    if (buttonStyle == null) {
                        CookieButton(spec, palette.accent, buttonSize, menu) { GlyphIcon(Glyph.GRID, palette.onAccent, 22.dp) }
                    } else {
                        SkinButton(buttonStyle, palette, buttonSize, menu, spec = spec) {
                            GlyphIcon(Glyph.GRID, buttonStyle.text ?: palette.onFunc, 22.dp)
                        }
                    }
                    if (tools) {
                        DropdownMenu(expanded = true, onDismissRequest = { tools = false }) {
                            Row {
                                listOf("←" to KeyEvent.KEYCODE_DPAD_LEFT, "↑" to KeyEvent.KEYCODE_DPAD_UP,
                                    "↓" to KeyEvent.KEYCODE_DPAD_DOWN, "→" to KeyEvent.KEYCODE_DPAD_RIGHT).forEach { (text, code) ->
                                    TextButton(onClick = { cursor(code) }) { Text(text, fontSize = 20.sp) }
                                }
                            }
                            listOf("Выделить всё" to android.R.id.selectAll, "Копировать" to android.R.id.copy,
                                "Вставить" to android.R.id.paste).forEach { (name, action) ->
                                DropdownMenuItem(text = { Text(name) }, onClick = { tools = false; edit(action) })
                            }
                            DropdownMenuItem(text = { Text("Настройки") }, onClick = { tools = false; openSettings() })
                        }
                    }
                    suggestions.forEachIndexed { index, value ->
                        val primary = index == suggestions.size / 2
                        val style = skin?.chips
                        val fill = if (primary) palette.accentSoft else palette.func
                        val ink = style?.text ?: if (primary) palette.onAccentSoft else palette.onFunc
                        Box(Modifier.weight(if (primary) 1.15f else 1f).height(40.dp)
                            .chipBackground(style, fill, RoundedCornerShape(20.dp)).clickable { pick(value) },
                            contentAlignment = Alignment.Center) {
                            Text(value, maxLines = 1, color = ink, fontSize = 15.sp,
                                fontWeight = if (primary) FontWeight.ExtraBold else FontWeight.SemiBold)
                        }
                    }
                }
                if (emoji) {
                    val symbols by produceState(emptyList<EmojiItem>()) {
                        value = withContext(Dispatchers.IO) {
                            context.assets.open("emoji/emoji.txt").bufferedReader().useLines(::bundledEmoji)
                        }
                    }
                    LazyVerticalGrid(GridCells.Adaptive(44.dp), modifier = Modifier.height((keyHeight * 4 + gap * 3 - 48.dp).coerceAtLeast(64.dp))) {
                        items(symbols) { item ->
                            IconButton(onClick = { press(KeyModel(item.symbol), item.symbol) },
                                modifier = Modifier.semantics { contentDescription = item.symbol }) {
                                EmojiGlyph(item, 30.dp, settings.emojiStyle)
                            }
                        }
                    }
                    TextButton(onClick = { press(KeyModel("ABC", KeyType.STICKERS), "") }) { Text("ABC") }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        rows.forEachIndexed { index, row ->
                            Row(Modifier.fillMaxWidth().height(keyHeight),
                                horizontalArrangement = Arrangement.Absolute.spacedBy(settings.gap?.dp ?: if (russian && page == 0) 4.dp else 5.dp)) {
                                row.keys.forEach { key ->
                                    val cell = Modifier.weight(key.weight).fillMaxHeight()
                                    if (key.type == KeyType.SPACER) Spacer(cell)
                                    else KeyboardKey(key, index, shift, enter, settings, palette, cell, preview, popup, press)
                                }
                            }
                        }
                    }
                }
            }
            popup.value?.let { state ->
                key(state.owner) { PopupBubbles(state, palette, LocalKeyFont.current, spec, skin?.animPopup ?: "POP") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyboardKey(key: KeyModel, row: Int, shift: ShiftState, enter: Int, settings: KeyboardSettings,
                        palette: KeyPalette, modifier: Modifier, preview: Boolean,
                        popup: MutableState<PopupState?>, press: (KeyModel, String) -> Unit) {
    val upper = shift != ShiftState.OFF
    val label = key.shownLabel(upper)
    val skin = LocalSkin.current
    val character = key.type == KeyType.CHARACTER
    val customFill = if (character) settings.colorKey else settings.colorFunc
    val colors = if (!character && customFill != 0)
        KeyColors(palette.func, palette.onFunc, palette.accent, palette.onAccent)
    else keyColors(key.type, shift, palette)
    val style = remember(skin, key, row, settings) {
        skin?.styleFor(key.type, key.label, row)?.let { original ->
            original.copy(
                material = if (customFill != 0) SkinMaterial.SOLID else original.material,
                fill = if (customFill != 0) null else original.fill,
                text = if (customFill != 0 || (character && settings.colorKeyText != 0)) null else original.text,
                radius = settings.radius ?: original.radius,
                opacity = (original.opacity ?: 1f) * settings.keyOpacity
            )
        }
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val anim = settings.animation ?: style?.pressAnim ?: Anims.fromEffect(style?.press, style?.pressScale)
    val progress by animateFloatAsState(if (pressed) 1f else 0f, spring(anim.damping, anim.stiffness * settings.speed * settings.speed), label = "press")
    val cache = remember { SkinKeyCache() }
    val fractions = shapeFractions(key.type)
    val fg = pressedLabelColor(style, colors, pressed)
    val variants = remember(key, upper) { key.variants(upper).distinct() }
    var showVariants by remember(key, upper) { mutableStateOf(false) }
    val hint = hintFor(label, variants)
    val holder = remember { CoordsHolder() }
    val backdrop = LocalBackdrop.current
    var repeated by remember(key) { mutableStateOf(false) }
    LaunchedEffect(pressed, key, preview) {
        if (!pressed) return@LaunchedEffect
        if (key.type == KeyType.BACKSPACE) {
            repeated = false
            delay(350)
            repeated = true
            while (true) {
                press(key, "")
                delay(65)
            }
        }
        if (!preview || key.type != KeyType.CHARACTER) return@LaunchedEffect
        val origin = keyPosIn(holder, backdrop) ?: return@LaunchedEffect
        val width = holder.coords?.size?.width ?: return@LaunchedEffect
        popup.value = PopupState(holder, origin.x + width / 2f, origin.y, label, variants, 0, false)
        try {
            delay(320)
        } finally {
            if (popup.value?.owner === holder) popup.value = null
        }
    }
    Box(modifier.onGloballyPositioned { holder.coords = it }.graphicsLayer { Anims.apply(this, anim, progress, settings.strength) }.drawBehind {
        val p = (progress * settings.strength).coerceIn(0f, 1f)
        val cap = (settings.radius ?: 16f).dp.toPx()
        val rest = when {
            settings.radius != null -> cap.coerceAtMost(size.minDimension / 2)
            key.type == KeyType.CHARACTER -> minOf(cap, fractions.first * size.minDimension)
            else -> fractions.first * size.minDimension
        }
        val peak = fractions.second * size.minDimension
        if (style == null) drawRoundRect(lerp(colors.bg, colors.activeBg, p), alpha = settings.keyOpacity, cornerRadius = CornerRadius(lerpF(rest, peak, p)))
        else drawSkinKey(style, colors, p, rest, peak, cache, backdrop) { keyPosIn(holder, backdrop) }
    }.combinedClickable(interactionSource = source, indication = null,
        onLongClick = if (variants.any { it != label } && key.type == KeyType.CHARACTER) ({ showVariants = true }) else null,
        onClick = {
            if (key.type != KeyType.BACKSPACE || !repeated) press(key, label)
            repeated = false
        }).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) {
        val glyph = when (key.type) {
            KeyType.SHIFT -> if (shift == ShiftState.CAPS_LOCK) Glyph.CAPS else Glyph.SHIFT
            KeyType.GLOBE -> Glyph.GLOBE
            KeyType.STICKERS -> Glyph.EMOJI
            KeyType.BACKSPACE -> Glyph.BACKSPACE
            KeyType.ENTER -> if (enter in EditorInfo.IME_ACTION_GO..EditorInfo.IME_ACTION_DONE) Glyph.ARROW else Glyph.RETURN
            else -> null
        }
        val slot = when (key.type) {
            KeyType.STICKERS -> "emoji_key"
            KeyType.ENTER -> if (glyph == Glyph.RETURN) "enter" else "go"
            KeyType.SHIFT -> if (shift == ShiftState.OFF) "shift" else "shift_on"
            else -> key.type.name.lowercase()
        }
        val iconSize = when (key.type) {
            KeyType.SHIFT, KeyType.BACKSPACE -> 22.dp
            KeyType.STICKERS -> 26.dp
            else -> 24.dp
        } * (style?.iconScale ?: 1f)
        if (glyph != null && LocalSkin.current?.iconStyle == "lucide" && hasLucideIcon(slot)) LucideIcon(slot, fg, iconSize)
        else if (glyph != null) GlyphIcon(glyph, fg, iconSize)
        else {
            val scale = (style?.fontScale ?: 1f) * settings.symbolScale
            val size = when (key.type) {
                KeyType.SPACE -> 13f
                KeyType.MODE_SYMBOLS, KeyType.SYMBOLS_PAGE -> 15f
                else -> 21.6f
            }
            val shadow = style?.textShadow?.let {
                val delta = 1.6f * LocalDensity.current.density
                Shadow(it, Offset(delta, delta), 0f)
            } ?: style?.textGlow?.let { Shadow(it, Offset.Zero, 16f) }
            val labelStyle = TextStyle(shadow = shadow, fontStyle = if (style?.italic == true) FontStyle.Italic else null,
                letterSpacing = style?.letterSpacing?.sp ?: TextUnit.Unspecified)
            Text(style?.label ?: label, fontSize = (size * scale).sp, maxLines = 1, softWrap = false, style = labelStyle,
                color = if (key.type == KeyType.SPACE) fg.copy(alpha = 0.72f) else fg,
                modifier = if (style?.labelEffect == LabelEffect.DOTS) Modifier.dotMatrix() else Modifier,
                fontFamily = if (settings.overrideFont) LocalKeyFont.current else resolveFontFamily(style?.font, LocalKeyFont.current), fontWeight = LocalKeyWeight.current)
        }
        if (key.type == KeyType.CHARACTER && hint != null && style?.hideHint != true)
            Text(hint, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp),
                fontSize = 9.sp, lineHeight = 9.sp, color = style?.hintColor ?: fg.copy(alpha = 0.55f), fontWeight = FontWeight.Bold)
        if (showVariants) DropdownMenu(expanded = true, onDismissRequest = { showVariants = false }) {
            variants.forEach { value ->
                DropdownMenuItem(text = { Text(value) }, onClick = { showVariants = false; press(key, value) })
            }
        }
    }
}
internal fun pressedLabelColor(st: KeyStyle?, colors: KeyColors, pressed: Boolean): Color = when {
    !pressed -> st?.text ?: colors.fg
    st == null -> colors.activeFg
    st.pressedText != null -> st.pressedText
    // фон нажатия задан темой — текст прежний; у контура и «без фона» подсветка полупрозрачная — тоже прежний;
    // иначе клавиша заливается акцентом, текст под него
    st.pressedFill != null || st.material == SkinMaterial.OUTLINE || st.material == SkinMaterial.NONE -> st.text ?: colors.fg
    else -> colors.activeFg
}
