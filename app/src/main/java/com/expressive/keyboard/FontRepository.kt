@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.expressive.keyboard

import androidx.compose.ui.text.font.*
import androidx.compose.runtime.staticCompositionLocalOf

object FontRepository {
    fun resolve(s: KeyboardSettings): FontFamily = when (s.fontStyle) {
        "SYSTEM" -> FontFamily.SansSerif
        "SERIF" -> FontFamily.Serif
        "MONOSPACE" -> FontFamily.Monospace
        "PIXEL" -> pixel
        "TEKTUR" -> tektur
        "MATRIX" -> matrixMono
        "MATRIX_SC" -> matrixMonoSc
        "GEIST" -> geist
        "INTER" -> inter
        else -> rounded
    }

    private val rounded by lazy {
        FontFamily(listOf(300, 400, 500, 600, 700, 800, 900).map { weight ->
            Font(R.font.nunito, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
        })
    }

    /** Пиксельный шрифт (Pixelify Sans, OFL): тема Minecraft и выбор «Пиксели» в настройках шрифта. */
    val pixel: FontFamily by lazy {
        FontFamily(
            listOf(400, 500, 600, 700).map { w ->
                Font(R.font.pixelify, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
            }
        )
    }

    /** Геометрический техно-шрифт Tektur (OFL): тема Неон и выбор «Tektur» в настройках шрифта. */
    val tektur: FontFamily by lazy {
        FontFamily(
            listOf(400, 500, 600, 700, 800, 900).map { w ->
                Font(R.font.tektur, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
            }
        )
    }

    /** Точечный матричный шрифт MatrixMonoPrint: тема Nothing (обычный и капитель SC). */
    val matrixMono: FontFamily by lazy {
        FontFamily(Font(R.font.matrix_mono, FontWeight.Normal))
    }

    val matrixMonoSc: FontFamily by lazy {
        FontFamily(Font(R.font.matrix_mono_sc, FontWeight.Normal))
    }

    /** Современный минималистичный шрифт Geist (OFL): тема Liquid Glass и выбор в настройках шрифта. */
    val geist: FontFamily by lazy {
        FontFamily(
            listOf(300, 400, 500, 600, 700, 800, 900).map { w ->
                Font(R.font.geist, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
            }
        )
    }

    /** Чистый современный шрифт Inter (OFL): тема Liquid Glass и выбор в настройках шрифта. */
    val inter: FontFamily by lazy {
        FontFamily(
            listOf(300, 400, 500, 600, 700, 800, 900).map { w ->
                Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
            }
        )
    }
}
val LocalKeyFont = staticCompositionLocalOf<FontFamily> { FontFamily.SansSerif }
