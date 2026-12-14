package com.expressive.keyboard

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.BitSet
import java.util.concurrent.ConcurrentHashMap

internal data class EmojiItem(val symbol: String, val sprite: Int)

// Preserve the slot numbers of the original sheets, including reserved skin tone slots.
internal fun bundledEmoji(lines: Sequence<String>): List<EmojiItem> {
    var next = 0
    return lines.mapNotNull { line ->
        val fields = line.split('\t')
        if (fields.size < 5) return@mapNotNull null
        val tones = if (fields[1].isEmpty()) 0 else fields[1].count { it == ' ' } + 1
        val reserved = fields.getOrNull(5)?.toIntOrNull() ?: tones
        val slot = if (reserved < 0) -1 else next
        if (slot >= 0) next += 1 + minOf(tones, reserved)
        EmojiItem(fields[0], slot)
    }.toList()
}

/** Встроенные стили эмодзи — картинки в листах 16×16, чтобы не скачивать шрифты. */
object EmojiStyles {
    const val SYSTEM = "SYSTEM"
    private const val CELL = 64
    private const val GRID = 16

    /** id → (название, лицензия). */
    val builtIn: List<Triple<String, String, String>> = listOf(
        Triple("twemoji", "Twemoji (Discord, X)", "CC-BY 4.0"),
        Triple("noto", "Noto (Google, Android)", "Apache 2.0"),
        Triple("blob", "Blob (Android 7)", "Apache 2.0"),
        Triple("openmoji", "OpenMoji", "CC BY-SA 4.0")
    )

    fun isImageStyle(style: String) = builtIn.any { it.first == style }

    private val have = ConcurrentHashMap<String, BitSet>()
    private val decoding = Mutex()
    private val sheets by lazy { LruCache<String, ImageBitmap>(4) }

    private fun index(context: Context, style: String): BitSet = have.getOrPut(style) {
        val bits = BitSet()
        runCatching {
            val s = context.assets.open("emoji/$style/index.txt").bufferedReader().use { it.readText() }
            for (i in s.indices) if (s[i] == '1') bits.set(i)
        }
        bits
    }

    fun has(context: Context, style: String, index: Int): Boolean = index >= 0 && index(context, style).get(index)

    fun cached(style: String, sheet: Int): ImageBitmap? = sheets.get("$style/$sheet")

    suspend fun sheet(context: Context, style: String, sheet: Int): ImageBitmap? {
        val key = "$style/$sheet"
        sheets.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            decoding.withLock {
                sheets.get(key) ?: runCatching {
                    context.assets.open("emoji/$key.webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
                }.getOrNull()?.also { sheets.put(key, it) }
            }
        }
    }

    fun srcOffset(index: Int): IntOffset {
        val i = index % (GRID * GRID)
        return IntOffset((i % GRID) * CELL, (i / GRID) * CELL)
    }

    val srcSize = IntSize(CELL, CELL)
}

@Composable
internal fun EmojiGlyph(item: EmojiItem, size: Dp, style: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val index = item.sprite
    val image = EmojiStyles.isImageStyle(style) && EmojiStyles.has(context, style, index)
    if (image) {
        val sheetNo = index / 256
        val sheet by key(style, sheetNo) {
            produceState(EmojiStyles.cached(style, sheetNo)) {
                if (value == null) value = EmojiStyles.sheet(context, style, sheetNo)
            }
        }
        val s = sheet
        if (s != null) {
            val src = EmojiStyles.srcOffset(index)
            Canvas(modifier.size(size)) {
                drawImage(
                    s, srcOffset = src, srcSize = EmojiStyles.srcSize,
                    dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.Medium
                )
            }
            return
        }
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Text(item.symbol, fontSize = (size.value * 0.78f).sp, maxLines = 1)
    }
}
