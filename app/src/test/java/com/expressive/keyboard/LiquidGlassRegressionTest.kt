package com.expressive.keyboard

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class LiquidGlassRegressionTest {
    @Test fun mergedGlassUsesTheSameInsetAndRadiusAsTheKey() {
        val style = KeyStyle(material = SkinMaterial.GLASS, inset = 1f, radius = 8f, pressedRadius = 12f)
        val rect = skinKeyRect(Size(60f, 80f), style, 2f)
        assertEquals(Rect(2f, 2f, 58f, 78f), rect)
        assertEquals(20f, skinKeyRadius(style, rect.minDimension, 3f, 5f, 0.5f, 2f), 0.001f)
    }

    @Test fun outlineIsVisibleAgainstLightAndDarkBackgrounds() {
        val light = glassOutline(Color.White)
        val dark = glassOutline(Color.Black)
        assertTrue(light.alpha > 0.35f && light.red < 0.5f)
        assertTrue(dark.alpha > 0.35f && dark.red > 0.9f)
    }

    @Test fun darkThemeCanExplicitlyClearLightOrbs() {
        val orb = SkinOrb(Color.White, 0.5f, 0.5f, 0.5f)
        assertEquals(listOf(orb), KeyboardSkin(orbs = listOf(orb), dark = KeyboardSkin()).forMode(true).orbs)
        assertTrue(KeyboardSkin(orbs = listOf(orb), dark = KeyboardSkin(orbsDeclared = true)).forMode(true).orbs.isEmpty())
    }
}
