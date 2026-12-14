package com.expressive.keyboard

import android.text.InputType
import android.view.inputmethod.InputConnection
import java.io.File
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class OfflineTest {
    @Test fun themeRoundTripAndColorBounds() {
        val max = ThemeFormat.fields.associateWith { if (it.rgb) 0x1000000 else it.values.lastIndex }
        val encoded = ThemeFormat.encode(max)
        assertEquals(max, ThemeFormat.decode(encoded))
        assertEquals(0xff000000.toInt(), Option.INK.color(1))
        assertEquals(0xffffffff.toInt(), Option.INK.color(0x1000000))
        assertEquals(0, Option.INK.color(0))
        for (excluded in listOf("CORRECTION", "PHOTO", "SOUND", "HAPTIC")) assertFalse(encoded.contains(excluded))
    }

    @Test fun malformedOrExecutableThemesFailClosed() {
        val base = ThemeFormat.encode(ThemeFormat.fields.associateWith { 0 })
        for (extra in listOf("\"script\":\"alert(1)\"", "\"url\":\"https://example.invalid\"",
            "\"INK\":1", "\"version\":1", "\"CORRECTION\":0", "\"FONT\":{}", "\"background\":true")) {
            assertThrows(IllegalArgumentException::class.java) { ThemeFormat.decode("{$extra," + base.drop(1)) }
        }
        for (bad in listOf("1.0", "1e2", "00", "-1", "16777217", "null", "[]", "true", "\"5\"")) {
            assertThrows(IllegalArgumentException::class.java) { ThemeFormat.decode(base.replace("\"INK\": 0", "\"INK\": $bad")) }
        }
        for (bad in listOf("{}", base.repeat(2), base + " ".repeat(4096), base.replace("\"version\": 1", "\"version\": 2"))) {
            assertThrows(IllegalArgumentException::class.java) { ThemeFormat.decode(bad) }
        }
    }

    @Test fun onlyLocalContentDocumentsAndBoundedReads() {
        assertTrue(isLocalProvider("content", "com.android.externalstorage.documents"))
        assertFalse(isLocalProvider("file", "com.android.externalstorage.documents"))
        assertFalse(isLocalProvider("content", "com.android.externalstorage.documents.other"))
        assertFalse(isLocalProvider("https", "example.invalid"))
        assertEquals(4096, ByteArray(4096).inputStream().bounded(4096).size)
        assertThrows(IllegalArgumentException::class.java) { ByteArray(4097).inputStream().bounded(4096) }
    }

    @Test fun localAssetsCoverLayoutsAndSymbols() {
        for (lang in listOf("ru", "en")) {
            val file = File("src/main/assets/dict/$lang.txt")
            val dict = file.useLines { LocalDictionary(it) }
            val prefix = if (lang == "ru") "пр" else "he"
            assertTrue(dict.complete(prefix).isNotEmpty())
            assertTrue(dict.complete(prefix).all { it.startsWith(prefix, true) })
        }
        val rows = KeyboardLayouts.numberPad(false)
        assertEquals(('0'..'9').toSet(), rows.flatMap { it.keys }.map { it.label.first() }.filter { it.isDigit() }.toSet())
        assertTrue('ё'.toString() in KeyVariantsCatalog.getVariantsFor("е", false))
        for (ru in listOf(false, true)) {
            val symbols = (1..2).flatMap { KeyboardLayouts.rows(ru, it) }.flatMap { it.keys }.map { it.label }
            assertTrue(symbols.containsAll(listOf("#", "@", "0", "!", "<", ">", if (ru) "₽" else "$")))
        }
        assertTrue(File("src/main/assets/emoji/emoji.txt").useLines { bundledEmoji(it) }.any { it.symbol == "😀" })
    }

    @Test fun deleteCompositionAndCorrectOnlyOnSpace() {
        val calls = mutableListOf<String>()
        val ic = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(InputConnection::class.java)) { _, method, args ->
            calls.add(method.name + (args?.firstOrNull() ?: "")); true
        } as InputConnection
        val dict = LocalDictionary(sequenceOf("hello"))
        val typing = EditorTyping { dict }
        typing.start(InputType.TYPE_CLASS_TEXT, 0, null, enabled = true)
        "hlelox".forEach { typing.type(ic, it.toString()) }
        assertTrue(typing.eraseLetter(ic))
        assertEquals("setComposingTexthlelo", calls.last())
        typing.type(ic, " ")
        assertTrue("commitTexthello" in calls)
        assertFalse(typing.eraseLetter(ic))
        assertTrue(typing.candidates.isEmpty())
        typing.type(ic, "😀")
        assertTrue("commitText😀" in calls)
    }
}
