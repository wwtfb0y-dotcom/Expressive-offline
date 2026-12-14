package com.expressive.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class PrivacyTest {
    @Test fun onlyOrdinaryProseCanCompose() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(allowsCorrection(text, 0, null))
        assertTrue(allowsCorrection(text or InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE, 0, ""))
        listOf(InputType.TYPE_NULL, InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE,
            InputType.TYPE_CLASS_DATETIME, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_PASSWORD, text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, text or InputType.TYPE_TEXT_VARIATION_URI,
            text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, text or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE
        ).forEach { assertFalse("inputType=$it", allowsCorrection(it, 0, null)) }
        assertFalse(allowsCorrection(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING, null))
        assertFalse(allowsCorrection(text, 0, "private"))
    }

    @Test fun unknownInputDoesNotBecomeADictionaryEntry() {
        val dict = LocalDictionary(sequenceOf("hello", "world", "молоко"))
        repeat(10) { dict.correct("madeupword"); dict.complete("madeupword") }
        assertTrue(dict.complete("madeup").isEmpty())
        assertEquals(listOf("Hello"), dict.complete("He"))
        assertEquals("hello", dict.correct("hlelo"))
        assertEquals("молоко", dict.correct("молкоо"))
        assertEquals("409183", dict.correct("409183"))
        assertEquals("hlelo", LocalDictionary(sequenceOf("hello", "hleol")).correct("hlelo"))
    }

    private fun recordingEditor(calls: MutableList<String>): InputConnection {
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(InputConnection::class.java)) { _, method, args ->
            calls.add(method.name + (args?.firstOrNull()?.let { " $it" } ?: ""))
            true
        } as InputConnection
    }

    @Test fun privateInputCommitsDirectlyWithoutReadingTheFieldOrUsingTheDictionary() {
        val calls = mutableListOf<String>()
        val editor = recordingEditor(calls)
        val typing = EditorTyping { error("Private field reached the dictionary") }
        val text = InputType.TYPE_CLASS_TEXT
        for (type in listOf(text or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_NULL)) {
            calls.clear()
            typing.start(type, 0, null, enabled = true)
            listOf("a", "б", "3").forEach { typing.type(editor, it) }
            typing.pick(editor, "hello")
            assertFalse(typing.eraseLetter(editor))
            typing.finishWord(editor)
            assertTrue(typing.candidates.isEmpty())
            assertEquals(listOf("commitText a", "commitText б", "commitText 3"), calls)
        }
    }

    @Test fun switchingFieldsClearsPendingCompositionAndRejectsLateSuggestions() {
        val calls = mutableListOf<String>()
        val editor = recordingEditor(calls)
        val typing = EditorTyping { LocalDictionary(sequenceOf("hello")) }
        typing.start(InputType.TYPE_CLASS_TEXT, 0, null, enabled = true)
        typing.type(editor, "h")
        typing.type(editor, "e")
        assertEquals(listOf("hello"), typing.candidates)
        calls.clear()
        typing.start(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING, null, enabled = true)
        typing.pick(editor, "hello")
        typing.type(editor, "1")
        typing.end()
        assertTrue(typing.candidates.isEmpty())
        assertEquals(listOf("commitText 1"), calls)
    }

    @Test fun bothBundledLayoutsHaveSymbolsAndLanguageSwitch() {
        for (russian in listOf(true, false)) {
            for (page in 0..2) {
                val rows = KeyboardLayouts.rows(russian, page)
                assertEquals(4, rows.size)
                assertTrue(rows.last().keys.any { it.type == KeyType.GLOBE })
                assertTrue(rows.last().keys.any { it.type == KeyType.ENTER })
            }
        }
        assertEquals("й", KeyboardLayouts.rows(true, 0).first().keys.first().label)
        assertEquals("q", KeyboardLayouts.rows(false, 0).first().keys.first().label)
    }

    @Test fun disablingCorrectionClearsTheWordAndAvoidsSubsequentDictionaryCalls() {
        val calls = mutableListOf<String>()
        val editor = recordingEditor(calls)
        var lookups = 0
        val typing = EditorTyping { lookups++; LocalDictionary(sequenceOf("hello")) }
        typing.start(InputType.TYPE_CLASS_TEXT, 0, null, enabled = true)
        typing.type(editor, "h")
        typing.type(editor, "e")
        assertTrue(typing.candidates.isNotEmpty())
        typing.end()
        assertTrue(typing.candidates.isEmpty())
        val previous = lookups
        calls.clear()
        typing.start(InputType.TYPE_CLASS_TEXT, 0, null, enabled = false)
        typing.type(editor, "l")
        typing.type(editor, " ")
        assertEquals(previous, lookups)
        assertEquals(listOf("commitText l", "commitText  "), calls)
    }

    @Test fun emojiStylesUseOnlyBundledSlots() {
        val items = bundledEmoji(sequenceOf("#group", "a\tb c\tname\tname\ttags",
            "x\t\tname\tname\ttags\t-1", "y\t\tname\tname\ttags"))
        assertEquals(listOf(0, -1, 3), items.map { it.sprite })
    }
}
