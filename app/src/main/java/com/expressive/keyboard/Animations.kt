package com.expressive.keyboard

import org.json.JSONObject

data class PressAnim(
    val id: String,
    val title: String,
    val scaleX: Float = 0.94f,
    val scaleY: Float = 0.94f,
    /** Сдвиг по вертикали, dp: плюс — вниз (вдавливание), минус — вверх (подпрыгивание). */
    val lift: Float = 0f,
    val rotate: Float = 0f,
    val alpha: Float = 1f,
    /** Упругость возврата: 0.2 — долго качается, 1 — без колебаний. */
    val damping: Float = 0.5f,
    /** Скорость возврата (жёсткость пружины). */
    val stiffness: Float = 600f,
    val custom: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("sx", scaleX.toDouble()).put("sy", scaleY.toDouble())
        .put("lift", lift.toDouble()).put("rot", rotate.toDouble()).put("alpha", alpha.toDouble())
        .put("damping", damping.toDouble()).put("stiffness", stiffness.toDouble())

    companion object {
        fun fromJson(o: JSONObject) = PressAnim(
            id = o.optString("id"), title = o.optString("title", "Своя"),
            scaleX = o.optDouble("sx", 0.94).toFloat().coerceIn(0.5f, 1.5f),
            scaleY = o.optDouble("sy", 0.94).toFloat().coerceIn(0.5f, 1.5f),
            lift = o.optDouble("lift", 0.0).toFloat().coerceIn(-16f, 16f),
            rotate = o.optDouble("rot", 0.0).toFloat().coerceIn(-45f, 45f),
            alpha = o.optDouble("alpha", 1.0).toFloat().coerceIn(0.1f, 1f),
            damping = o.optDouble("damping", 0.5).toFloat().coerceIn(0.15f, 1f),
            stiffness = o.optDouble("stiffness", 600.0).toFloat().coerceIn(100f, 3000f),
            custom = true
        )
    }
}

object Anims {
    val presets = listOf(
        // возврат короткий: каждый кадр анимации — перерисовка всей клавиатуры, долгие покачивания грели телефон
        PressAnim("scale", "Сжатие", 0.94f, 0.94f, damping = 0.8f, stiffness = 1400f),
        PressAnim("jelly", "Желе", 1.07f, 0.93f, damping = 0.45f, stiffness = 1100f),
        PressAnim("bounce", "Пружина", 1.07f, 1.07f, damping = 0.55f, stiffness = 1200f),
        PressAnim("sink", "Вдавливание", 0.98f, 0.98f, lift = 2.5f, damping = 0.85f, stiffness = 1400f),
        PressAnim("pop", "Прыжок", 1.1f, 1.1f, lift = -5f, damping = 0.5f, stiffness = 1000f),
        PressAnim("squish", "Расплющивание", 1.12f, 0.82f, lift = 2f, damping = 0.5f, stiffness = 1000f),
        PressAnim("tilt", "Наклон", 0.95f, 0.95f, rotate = -6f, damping = 0.55f, stiffness = 1000f),
        PressAnim("fade", "Затухание", 0.97f, 0.97f, alpha = 0.5f, damping = 1f, stiffness = 1200f),
        PressAnim("twist", "Вихрь", 0.87f, 0.87f, lift = -3f, rotate = 16f, damping = 0.56f, stiffness = 1250f),
        PressAnim("stretch", "Растяжение", 0.83f, 1.19f, lift = -2f, damping = 0.48f, stiffness = 1150f),
        PressAnim("none", "Без анимации", 1f, 1f, damping = 1f, stiffness = 1500f)
    )

    /** Анимация из темы — та же формула, что у готовых. */
    fun fromEffect(e: PressEffect?, pressScale: Float?): PressAnim = when (e) {
        PressEffect.JELLY -> presets[1]
        PressEffect.BOUNCE -> presets[2].let { if (pressScale != null) it.copy(scaleX = pressScale, scaleY = pressScale) else it }
        PressEffect.SINK -> presets[3]
        PressEffect.NONE -> presets.last()
        else -> presets[0].let { if (pressScale != null) it.copy(scaleX = pressScale, scaleY = pressScale) else it }
    }
    /** a — прогресс нажатия (может «перелетать» за 1 и уходить ниже 0 у упругих анимаций). */
    fun apply(scope: androidx.compose.ui.graphics.GraphicsLayerScope, anim: PressAnim, a: Float, strength: Float) {
        val k = a * strength
        scope.scaleX = 1f + (anim.scaleX - 1f) * k
        scope.scaleY = 1f + (anim.scaleY - 1f) * k
        if (anim.lift != 0f) scope.translationY = anim.lift * scope.density * k
        if (anim.rotate != 0f) scope.rotationZ = anim.rotate * k
        if (anim.alpha < 1f) scope.alpha = (1f - (1f - anim.alpha) * k.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }
}
