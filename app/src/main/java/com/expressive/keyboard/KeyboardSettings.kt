package com.expressive.keyboard

import android.content.Context
import org.json.JSONObject

/** All persisted values are finite choices made on the settings screen. */
enum class Option(val title: String, val values: List<String>, val rgb: Boolean = false) {
    DESIGN("Дизайн", listOf("Expressive", "Material", "Liquid Glass", "Classic", "Neon", "Neumorph", "Minecraft", "Samsung", "Nothing")),
    MODE("Тема", listOf("Системная", "Светлая", "Тёмная", "AMOLED")),
    FONT("Шрифт", listOf("Из темы", "Nunito", "Системный", "Serif", "Mono", "Pixelify", "Tektur", "Matrix", "Matrix SC", "Geist", "Inter")),
    SHAPE("Форма", listOf("Из темы") + ExpressiveShapePreset.entries.map { it.title }),
    ANIMATION("Анимация нажатия", listOf("Из темы") + Anims.presets.map { it.title }),
    EMOJI("Стиль эмодзи", listOf("Системный") + EmojiStyles.builtIn.map { "${it.second} · ${it.third}" }),
    BACKGROUND("Цвет фона", emptyList(), true),
    KEYS("Цвет клавиш", emptyList(), true),
    INK("Цвет символов", emptyList(), true),
    FUNCTION("Цвет функциональных клавиш", emptyList(), true),
    OPACITY("Непрозрачность клавиш", listOf("100%", "85%", "70%", "50%", "30%", "10%")),
    GAP("Расстояние между клавишами", listOf("Из темы", "2 dp", "4 dp", "6 dp", "8 dp")),
    HEIGHT("Высота клавиатуры", listOf("100%", "80%", "90%", "110%", "120%", "130%")),
    SIZE("Размер символов", listOf("100%", "80%", "90%", "110%", "120%", "130%")),
    SPEED("Скорость нажатия", listOf("100%", "60%", "80%", "120%", "150%")),
    STRENGTH("Интенсивность анимации", listOf("100%", "0%", "50%", "75%", "125%", "150%")),
    SOUND("Звук клавиш", listOf("Выключен", "Системный") + KeySoundStyle.synthesized.map { it.title }),
    HAPTIC("Вибрация", listOf("Системная", "Выключена", "Слабая", "Средняя", "Сильная")),
    CORRECTION("Локальная автокоррекция", listOf("Включена", "Выключена")),
    RADIUS("Скругление клавиш", listOf("Из темы", "4 dp", "8 dp", "16 dp", "24 dp")),
    COLOR("Палитра", listOf("Material You", "Фиолетовая", "Зелёная", "Синяя", "Розовая"));

    fun valid(value: Int) = if (rgb) value in 0..0x1000000 else value in values.indices
    fun label(value: Int) = if (!rgb) values[value] else if (value == 0) "Из темы" else "#%06X".format(value - 1)
    fun color(value: Int) = if (value == 0) 0 else (value - 1) or 0xff000000.toInt()
    fun factor(index: Int) = values[index].removeSuffix("%").toFloat() / 100f
}

class AppearancePreferences(context: Context) {
    private val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    fun get(option: Option): Int = preferences.getInt(option.name, 0).takeIf(option::valid) ?: 0

    fun select(option: Option, index: Int) {
        require(option.valid(index))
        preferences.edit().putInt(option.name, index).apply()
    }

    fun snapshot() = ThemeFormat.fields.associateWith(::get)

    fun applyTheme(values: Map<Option, Int>) {
        ThemeFormat.validate(values)
        val editor = preferences.edit()
        values.forEach { (option, value) -> editor.putInt(option.name, value) }
        editor.apply()
    }

    fun saveSlot(slot: Int) {
        require(slot in 1..3)
        val editor = preferences.edit()
        snapshot().forEach { (option, value) -> editor.putInt("slot$slot.${option.name}", value) }
        editor.apply()
    }

    fun restoreSlot(slot: Int): Boolean {
        require(slot in 1..3)
        val values = ThemeFormat.fields.associateWith { preferences.getInt("slot$slot.${it.name}", -1) }
        if (values.any { !it.key.valid(it.value) }) return false
        applyTheme(values)
        return true
    }

    fun settings(): KeyboardSettings {
        val design = get(Option.DESIGN)
        val font = get(Option.FONT)
        val color = get(Option.COLOR)
        return KeyboardSettings(
            themeMode = listOf("SYSTEM", "LIGHT", "DARK", "AMOLED")[get(Option.MODE)],
            design = design,
            fontStyle = if (font == 0) designFonts[design] else fonts[font - 1],
            fontWeight = listOf(700, 500, 400, 400, 500, 600, 500, 400, 400)[design],
            shape = ExpressiveShapePreset.entries.getOrNull(get(Option.SHAPE) - 1)
                ?: if (design == 0) ExpressiveShapePreset.COOKIE_12 else ExpressiveShapePreset.CIRCLE,
            animation = Anims.presets.getOrNull(get(Option.ANIMATION) - 1),
            emojiStyle = EmojiStyles.builtIn.getOrNull(get(Option.EMOJI) - 1)?.first ?: EmojiStyles.SYSTEM,
            sound = get(Option.SOUND),
            hapticMode = get(Option.HAPTIC),
            colorBackground = Option.BACKGROUND.color(get(Option.BACKGROUND)),
            colorKey = Option.KEYS.color(get(Option.KEYS)),
            colorKeyText = Option.INK.color(get(Option.INK)),
            colorFunc = Option.FUNCTION.color(get(Option.FUNCTION)),
            keyOpacity = Option.OPACITY.factor(get(Option.OPACITY)),
            gap = (get(Option.GAP) * 2).takeIf { it != 0 },
            heightScale = Option.HEIGHT.factor(get(Option.HEIGHT)),
            symbolScale = Option.SIZE.factor(get(Option.SIZE)),
            speed = Option.SPEED.factor(get(Option.SPEED)),
            strength = Option.STRENGTH.factor(get(Option.STRENGTH)),
            overrideFont = font != 0,
            correct = get(Option.CORRECTION) == 0,
            radius = listOf(null, 4f, 8f, 16f, 24f)[get(Option.RADIUS)],
            colorSource = if (color == 0) "DYNAMIC" else "SEED",
            seedColor = listOf(0xff6750a4, 0xff6750a4, 0xff38744a, 0xff245aa8, 0xff9f4165)[color].toInt()
        )
    }

    companion object {
        private val designFonts = listOf("ROUNDED", "SYSTEM", "INTER", "SYSTEM", "TEKTUR", "ROUNDED", "PIXEL", "SYSTEM", "MATRIX")
        private val fonts = listOf("ROUNDED", "SYSTEM", "SERIF", "MONOSPACE", "PIXEL", "TEKTUR", "MATRIX", "MATRIX_SC", "GEIST", "INTER")
    }
}

data class KeyboardSettings(
    val design: Int = 0,
    val themeMode: String = "SYSTEM",
    val colorSource: String = "DYNAMIC",
    val seedColor: Int = 0xff6750a4.toInt(),
    val fontStyle: String = "ROUNDED",
    val fontWeight: Int = 700,
    val shape: ExpressiveShapePreset = ExpressiveShapePreset.COOKIE_12,
    val radius: Float? = null,
    val animation: PressAnim? = null,
    val emojiStyle: String = EmojiStyles.SYSTEM,
    val sound: Int = 0,
    val hapticMode: Int = 0,
    val gap: Int? = null,
    val heightScale: Float = 1f,
    val symbolScale: Float = 1f,
    val speed: Float = 1f,
    val strength: Float = 1f,
    val overrideFont: Boolean = false,
    val correct: Boolean = true,
    val colorBackground: Int = 0,
    val colorKey: Int = 0,
    val colorKeyText: Int = 0,
    val colorFunc: Int = 0,
    val colorFuncText: Int = 0,
    val colorAccent: Int = 0,
    val colorAccentText: Int = 0,
    val keyOpacity: Float = 1f
)

internal fun builtInSkin(context: Context, design: Int): KeyboardSkin? {
    val name = listOf("", "material", "liquid_glass", "classic", "neon", "neumorph", "minecraft", "samsung", "nothing")[design]
    if (name.isEmpty()) return null
    val json = context.assets.open("themes/$name.json").bufferedReader().use { it.readText() }
    return SkinParser.parse(JSONObject(json).getJSONObject("skin"))
}

internal fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
