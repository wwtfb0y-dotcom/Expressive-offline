package com.expressive.keyboard

import androidx.compose.runtime.Immutable
import kotlin.math.max

enum class KeyType { CHARACTER, SHIFT, BACKSPACE, MODE_SYMBOLS, SYMBOLS_PAGE, GLOBE, STICKERS, SPACE, ENTER, SPACER }

enum class ShiftState { OFF, SINGLE, CAPS_LOCK }

@Immutable
data class KeyModel(
    val label: String,
    val type: KeyType = KeyType.CHARACTER,
    val weight: Float = 1f,
    val extraVariants: List<String> = emptyList(),
    val customVariants: List<String>? = null
) {
    fun variants(upper: Boolean): List<String> {
        if (customVariants != null) return customVariants
        if (type != KeyType.CHARACTER) return extraVariants
        return KeyVariantsCatalog.getVariantsFor(label, upper)
    }

    fun shownLabel(upper: Boolean) = if (upper && type == KeyType.CHARACTER) label.uppercase() else label
}

@Immutable
data class KeyRow(val keys: List<KeyModel>, val heightWeight: Float = 1f)

object KeyVariantsCatalog {
    private val variantsMap: Map<String, List<String>> = mapOf(
        "и" to listOf("ї", "й", "і"), "е" to listOf("5", "є", "ё", "э"), "ь" to listOf("ы", "ъ", "ѣ"),
        "ш" to listOf("щ", "8", "ш"), "щ" to listOf("ш", "9", "щ"), "й" to listOf("ї", "1", "і"),
        "ц" to listOf("@", "2", "ц"), "у" to listOf("ў", "3", "у"), "к" to listOf("$", "4", "к"),
        "н" to listOf("%", "6", "н"), "г" to listOf("ґ", "7", "г"), "з" to listOf("№", "0", "з"),
        "х" to listOf("[", "ъ", "]"), "ф" to listOf("~", "ф", "|"), "ы" to listOf("і", "ы", "ї"),
        "в" to listOf("#", "в", "№"), "а" to listOf("@", "а", "&"), "п" to listOf("§", "п", "¶"),
        "р" to listOf("₽", "р", "®"), "о" to listOf("°", "о", "º"), "л" to listOf("/", "л", "\\"),
        "д" to listOf(":", "д", ";"), "ж" to listOf("\"", "ж", "'"), "э" to listOf("є", "э", "ё"),
        "я" to listOf("«", "я", "»"), "ч" to listOf("<", "ч", ">"), "с" to listOf("©", "с", "$"),
        "м" to listOf("µ", "м", "№"), "т" to listOf("™", "т", "+"), "б" to listOf("„", "б", "“"),
        "ю" to listOf("…", "ю", "•"),
        // у верхнего ряда цифра стоит ровно посередине (size / 2) — она выбирается удержанием без сдвига, как у q/w/r/t/p
        "a" to listOf("à", "á", "â", "ä", "æ", "ã"), "e" to listOf("è", "é", "ê", "3", "ë", "ē"),
        "i" to listOf("ì", "í", "î", "8", "ï", "ī"), "o" to listOf("ò", "ó", "ô", "9", "ö", "õ", "ø"),
        "u" to listOf("ù", "ú", "û", "7", "ü", "ū"), "c" to listOf("ç", "ć", "č"), "n" to listOf("ñ", "ń", "ň"),
        "s" to listOf("ß", "ś", "š"), "y" to listOf("ÿ", "ý", "6", "¥"), "z" to listOf("ž", "ź", "ż"),
        "q" to listOf("!", "1", "@"), "w" to listOf("@", "2", "#"), "r" to listOf("$", "4", "®"),
        "t" to listOf("%", "5", "™"), "p" to listOf("[", "0", "]"), "d" to listOf("ď", "đ", "$"),
        "f" to listOf("%", "f", "&"), "g" to listOf("ğ", "g", "*"), "h" to listOf("(", "h", ")"),
        "j" to listOf("-", "j", "+"), "k" to listOf(":", "k", ";"), "l" to listOf("ł", "l", "/"),
        "x" to listOf("×", "x", "÷"), "v" to listOf("!", "v", "?"), "b" to listOf("\"", "b", "'"),
        "m" to listOf("µ", "m", "№"),
        "1" to listOf("¹", "½", "⅓", "¼"), "2" to listOf("²", "⅔", "№"), "3" to listOf("³", "¾", "⅜"),
        "4" to listOf("⁴", "₽", "$", "€"), "5" to listOf("⁵", "‰", "⅝"), "6" to listOf("⁶", "^", "↑"),
        "7" to listOf("⁷", "&", "⅞"), "8" to listOf("⁸", "∞", "×"), "9" to listOf("⁹", "(", "«"),
        "0" to listOf("°", "∅", "⁰"), "." to listOf("…", "!", "?", ",", ":"),
        "," to listOf(";", "!", "?", "—", "…"),
        "-" to listOf("–", "—", "•", "±"), "+" to listOf("±", "×", "÷", "="),
        // сам знак стоит в середине — это вариант по умолчанию (ровно посередине выбирается при удержании и сдвиге);
        // раньше его не было в списке, и лёгкий сдвиг пальца на «"» вводил «„» или ««»
        "\"" to listOf("«", "»", "\"", "„", "“"), "'" to listOf("‘", "’", "'", "`"),
        "?" to listOf("¿", "?", "‽"), "!" to listOf("¡", "!", "‼"),
        "؟" to listOf("?", "؟", "!"), "،" to listOf("؛", ":", "،", ",", "'", "\""),
        "؛" to listOf(";", "؛", ":"), "٪" to listOf("%", "٪", "‰"),
        "۱" to listOf("1", "۱"), "۲" to listOf("2", "۲"), "۳" to listOf("3", "۳"),
        "۴" to listOf("4", "۴"), "۵" to listOf("5", "۵"), "۶" to listOf("6", "۶"),
        "۷" to listOf("7", "۷"), "۸" to listOf("8", "۸"), "۹" to listOf("9", "۹"),
        "۰" to listOf("0", "۰")
    )

    /** Валюты: на любой из них удержанием — остальные, сама она посередине. */
    private val CURRENCIES = listOf("$", "€", "£", "¥", "₽", "₴", "₸", "₹", "₺", "₩", "₿", "¢")
    private val currencyVariants: Map<String, List<String>> = buildMap {
        val more = listOf("₪", "₼", "₾", "֏", "฿", "₫", "₱", "₮", "৳", "﷼")
        for (c in CURRENCIES + more) {
            val others = (CURRENCIES - c).take(6).toMutableList()
            others.add(others.size / 2, c)
            put(c, others)
        }
    }

    fun getVariantsFor(label: String, upper: Boolean): List<String> {
        val base = variantsMap[label.lowercase()] ?: currencyVariants[label] ?: listOf(label)
        return if (upper) base.map { it.uppercase() } else base
    }
}

object KeyboardLayouts {
    internal const val NUMBER_PAD_SPACE_LABEL = "␣"

    /** Четыре ряда для полей чисел и телефонов. */
    fun numberPad(phone: Boolean): List<KeyRow> {
        fun c(l: String, vararg more: String) = KeyModel(l, customVariants = more.toList().ifEmpty { null })
        val back = KeyModel("⌫", KeyType.BACKSPACE)
        val enter = KeyModel("↵", KeyType.ENTER)
        val space = KeyModel(NUMBER_PAD_SPACE_LABEL, KeyType.SPACE)
        return listOf(
            KeyRow(listOf(c("1"), c("2"), c("3"), back)),
            KeyRow(listOf(c("4"), c("5"), c("6"), enter)),
            KeyRow(listOf(c("7"), c("8"), c("9"), if (phone) c("*") else c(".", ","))),
            KeyRow(
                if (phone) listOf(c("+", "-", "+", "±"), c("0"), c("#"), space)
                else listOf(c("-"), c("0"), c("+"), space)
            )
        )
    }

    private fun c(vararg s: String): List<KeyModel> = s.map { KeyModel(it) }
    private fun gap(w: Float) = KeyModel("", KeyType.SPACER, w)
    private fun shift(w: Float) = KeyModel("⇧", KeyType.SHIFT, w)
    private fun back(w: Float) = KeyModel("⌫", KeyType.BACKSPACE, w)
    private val punctuation = listOf("!", ",", ".", "?", ":")
    private val rtlArabicPunctuation = listOf("!", "،", ".", "؟", ":")

    /** Удержание «,» и «.» — как в Gboard: вариант по умолчанию стоит в середине. */
    private val RTL_COMMA_VARIANTS = listOf("؛", ":", "،", "؟")
    private val COMMA_VARIANTS = listOf(";", ":", ",", "'", "\"")
    private val PERIOD_VARIANTS = listOf("?", "!", "…", ".", ",", ":", "-")
    private val RTL_PERIOD_VARIANTS = listOf("؟", "!", "…", ".", "،", ":", "-")
    private fun slotKey(symbol: String, arabicRtl: Boolean = false): KeyModel? {
        val s = symbol.trim().take(4)
        if (s.isEmpty()) return null
        if (arabicRtl && s == ",") return KeyModel("،", weight = 1f, customVariants = RTL_COMMA_VARIANTS)
        return KeyModel(
            s, weight = 1f, customVariants = when (s) {
                "," -> COMMA_VARIANTS
                "." -> if (arabicRtl) RTL_PERIOD_VARIANTS else PERIOD_VARIANTS
                else -> null
            }
        )
    }

    /**
     * Нижний ряд: ?123 · 🌐 · 😀 · [своя клавиша] · пробел · [своя клавиша] · ввод;
     * на страницах символов вместо своих клавиш «,» и «.» по бокам пробела.
     * Скрытые кнопки отдают ширину пробелу.
     * Удержание 🌐 — список языков.
     */
    private fun bottom(
        mode: String, space: String, letters: Boolean, globe: Boolean, emoji: Boolean, punct: Boolean,
        languages: List<String>, leftSlot: String = "", rightSlot: String = "", arabicRtl: Boolean = false
    ): KeyRow {
        // «,» и «.» — только на страницах символов (?123), на буквах — клавиши, выбранные в настройках
        val withPunct = punct && !letters
        val left = if (letters) slotKey(leftSlot, arabicRtl) else null
        val right = if (letters) slotKey(rightSlot, arabicRtl) else null
        // ряд — 11 долей, как ряд из 11 букв; пробел забирает всё, что осталось от остальных клавиш. Раньше каждая
        // добавленная клавиша («,» у пробела) отнимала ширину только у пробела, и он становился совсем узким
        val small = listOf(globe, emoji, withPunct, withPunct, left != null, right != null).count { it }
        val tight = small >= 3
        val modeW = if (tight) 1.3f else 1.5f
        val enterW = if (tight) 1.4f else 1.6f
        val sideW = if (tight) 0.9f else 1f
        val others = modeW + enterW + (if (globe) sideW else 0f) + (if (emoji) sideW else 0f) + (if (withPunct) 2 * sideW else 0f) +
            (if (left != null) sideW else 0f) + (if (right != null) sideW else 0f)
        val spaceWeight = max(4.4f, 11f - others)
        return KeyRow(
            buildList {
                add(KeyModel(mode, KeyType.MODE_SYMBOLS, modeW, if (letters && !withPunct) (if (arabicRtl) rtlArabicPunctuation else punctuation) else emptyList()))
                if (globe) add(KeyModel("globe", KeyType.GLOBE, sideW, if (languages.size > 1) languages else emptyList()))
                if (emoji) add(KeyModel("emoji", KeyType.STICKERS, sideW))
                if (withPunct) add(KeyModel(if (arabicRtl) "،" else ",", weight = sideW, customVariants = if (arabicRtl) RTL_COMMA_VARIANTS else COMMA_VARIANTS))
                left?.let { add(it.copy(weight = sideW)) }
                add(KeyModel(space, KeyType.SPACE, spaceWeight))
                right?.let { add(it.copy(weight = sideW)) }
                if (withPunct) add(KeyModel(".", weight = sideW, customVariants = if (arabicRtl) RTL_PERIOD_VARIANTS else PERIOD_VARIANTS))
                add(KeyModel("enter", KeyType.ENTER, enterW))
            }
        )
    }

    const val NUMBER_ROW_WEIGHT = 0.78f
    private val numberRow = KeyRow(c("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), NUMBER_ROW_WEIGHT)

    private val englishLetters = listOf(
        KeyRow(c("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")),
        KeyRow(listOf(gap(0.45f)) + c("a", "s", "d", "f", "g", "h", "j", "k", "l") + gap(0.45f)),
        // без лишних промежутков у Shift и ⌫: строка совпадает по ширине со второй, а зазор до букв — общий
        KeyRow(listOf(shift(1.35f)) + c("z", "x", "c", "v", "b", "n", "m") + back(1.55f))
    )

    private val russianLetters = listOf(
        KeyRow(c("й", "ц", "у", "к", "е", "н", "г", "ш", "щ", "з", "х")),
        KeyRow(c("ф", "ы", "в", "а", "п", "р", "о", "л", "д", "ж", "э")),
        KeyRow(listOf(shift(1.3f)) + c("я", "ч", "с", "м", "и", "т", "ь", "б", "ю") + back(1.5f))
    )

    private val symbols1 = listOf(
        KeyRow(c("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")),
        KeyRow(c("@", "#", "₽", "_", "&", "-", "+", "(", ")", "/")),
        KeyRow(listOf(KeyModel("=\\<", KeyType.SYMBOLS_PAGE, 1.45f)) + c("*", "\"", "'", ":", ";", "!", "?") + back(1.5f))
    )

    private val symbols2 = listOf(
        KeyRow(c("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆")),
        KeyRow(c("£", "€", "$", "¥", "^", "°", "=", "{", "}", "\\")),
        // «<» и «>» в английской раскладке и в вариантах удержания недоступны, поэтому клавиши нужны здесь.
        // «®» и «™» остаются доступны удержанием «р»/«т», «№» — удержанием «з»
        KeyRow(listOf(KeyModel("?123", KeyType.SYMBOLS_PAGE, 1.45f)) + c("%", "©", "№", "[", "]", "<", ">") + back(1.5f))
    )
    fun rows(russian: Boolean, page: Int): List<KeyRow> {
        val letters = if (russian) russianLetters else englishLetters
        val rows = when (page) {
            1 -> if (russian) symbols1 else symbols1.map { row ->
                row.copy(keys = row.keys.map { if (it.label == "₽") KeyModel("$") else it })
            }
            2 -> symbols2
            else -> letters
        }
        val mode = if (page == 0) "?123" else if (russian) "АБВ" else "ABC"
        return rows + bottom(mode, if (russian) "Русский" else "English", page == 0,
            globe = true, emoji = true, punct = true, languages = emptyList())
    }
}
