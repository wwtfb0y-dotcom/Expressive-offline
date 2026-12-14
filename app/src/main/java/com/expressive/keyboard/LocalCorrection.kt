package com.expressive.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo

/** Allow only ordinary prose. Unknown fields, digits, passwords, URLs and identifiers use direct input. */
internal fun allowsCorrection(type: Int, options: Int, privateOptions: String?): Boolean {
    if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
    if (type and (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE) != 0) return false
    if (options and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0 || !privateOptions.isNullOrBlank()) return false
    return type and InputType.TYPE_MASK_VARIATION in setOf(
        InputType.TYPE_TEXT_VARIATION_NORMAL, InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
        InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE
    )
}

/** Contains only bundled words. No input-dependent cache. */
internal class LocalDictionary(words: Sequence<String>, private val typos: Map<String, String> = emptyMap()) {
    private val ranked = words.map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()
    private val vocabulary = ranked.toHashSet()
    private val byPrefix = ranked.groupBy { it.take(2).lowercase() }
    private val byLength = ranked.take(8000).groupBy { it.length }

    fun complete(prefix: String): List<String> {
        if (prefix.length !in 2..40) return emptyList()
        return byPrefix[prefix.take(2).lowercase()].orEmpty().asSequence().filter { it.startsWith(prefix, ignoreCase = true) && it.length > prefix.length }
            .take(3).map { matchCase(prefix, it) }.toList()
    }

    fun correct(word: String): String {
        if (word.length !in 4..40 || word.any { !it.isLetter() } || word.all { it.isUpperCase() }) return word
        val lower = word.lowercase()
        if (lower in vocabulary) return word
        typos[lower]?.let { return matchCase(word, it) }
        // Correct an adjacent transposition only when there is exactly one frequent candidate.
        val matches = byLength[lower.length].orEmpty().filter { candidate ->
            val i = lower.indices.firstOrNull { lower[it] != candidate[it] } ?: return@filter false
            i < lower.lastIndex && lower[i] == candidate[i + 1] && lower[i + 1] == candidate[i] &&
                lower.regionMatches(i + 2, candidate, i + 2, lower.length - i - 2)
        }
        return matches.singleOrNull()?.let { matchCase(word, it) } ?: word
    }

    private fun matchCase(original: String, replacement: String) =
        if (original.first().isUpperCase()) replacement.replaceFirstChar { it.uppercase() } else replacement
}
