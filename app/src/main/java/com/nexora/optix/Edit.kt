package com.nexora.optix

import kotlin.math.pow

/** All edits are parameters applied to the untouched original. */
data class Edit(
    val exposure: Float = 0f, val brightness: Float = 0f, val contrast: Float = 0f,
    val highlights: Float = 0f, val shadows: Float = 0f, val saturation: Float = 0f,
    val temperature: Float = 0f, val tint: Float = 0f, val vignette: Float = 0f,
    val straighten: Float = 0f, val turns: Int = 0, val flip: Boolean = false, val crop: Int = 0, val sharpness: Float = 0f
)

/** Sliders run from -1 to 1. distance2 is 0 at the image centre and 1 in a corner. */
fun tone(argb: Int, e: Edit, distance2: Float): Int {
    val gain = 2f.pow(e.exposure * 2)
    var r = (argb shr 16 and 255) / 255f * gain
    var g = (argb shr 8 and 255) / 255f * gain
    var b = (argb and 255) / 255f * gain
    val light = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
    val lift = e.brightness * 0.25f + e.highlights * 0.3f * light * light +
        e.shadows * 0.3f * (1 - light) * (1 - light)
    r += lift + e.temperature * 0.12f
    g += lift - e.tint * 0.1f
    b += lift - e.temperature * 0.12f
    val c = 1 + e.contrast * 0.6f
    r = (r - 0.5f) * c + 0.5f
    g = (g - 0.5f) * c + 0.5f
    b = (b - 0.5f) * c + 0.5f
    val grey = 0.299f * r + 0.587f * g + 0.114f * b
    val s = 1 + e.saturation
    val edge = 1 - e.vignette.coerceAtLeast(0f) * 0.7f * distance2
    fun out(v: Float) = ((grey + (v - grey) * s) * edge * 255 + 0.5f).toInt().coerceIn(0, 255)
    return (argb and -0x1000000) or (out(r) shl 16) or (out(g) shl 8) or out(b)
}

val PRESETS = listOf(
    "None" to Edit(),
    "Vivid" to Edit(contrast = 0.15f, saturation = 0.3f),
    "Warm film" to Edit(contrast = -0.1f, shadows = 0.2f, temperature = 0.25f, vignette = 0.2f),
    "Cool" to Edit(temperature = -0.25f, contrast = 0.1f),
    "Mono" to Edit(saturation = -1f, contrast = 0.2f)
)
