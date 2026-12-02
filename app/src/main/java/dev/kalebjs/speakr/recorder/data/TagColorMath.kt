package dev.kalebjs.speakr.recorder.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

private val Hex6 = Regex("^#[0-9a-fA-F]{6}$")
private val Hex3 = Regex("^#[0-9a-fA-F]{3}$")

private const val NEUTRAL_SATURATION = 0.12f
private const val WHITE_LIGHTNESS = 0.85f
private const val BLACK_LIGHTNESS = 0.15f

/** `#RRGGBB` (or the shorthand `#RGB`) to opaque ARGB, else null. */
fun parseTagColor(hex: String?): Int? {
    val value = hex?.trim()
    val rgb = when {
        value == null -> null
        Hex6.matches(value) -> value.substring(1)
        Hex3.matches(value) -> value.substring(1).map { "$it$it" }.joinToString("")
        else -> null
    } ?: return null
    return (0xFF shl 24) or rgb.toInt(16)
}

/** White text is the default; very light tag colors need black instead. */
fun prefersDarkTextOn(argb: Int): Boolean = relativeLuminance(argb) > 0.5

/** Human name used only by screen readers, since the UI is deliberately label-free. */
fun tagColorName(argb: Int?): String {
    if (argb == null) return "No color"
    val hsl = hslOf(argb)
    return if (hsl.saturation < NEUTRAL_SATURATION) {
        neutralColorName(hsl.lightness)
    } else {
        hueColorName(hsl.hue ?: 0f)
    }
}

private fun neutralColorName(lightness: Float): String = when {
    lightness > WHITE_LIGHTNESS -> "White"
    lightness < BLACK_LIGHTNESS -> "Black"
    else -> "Gray"
}

private fun hueColorName(hue: Float): String = when {
    hue < 15f -> "Red"
    hue < 45f -> "Orange"
    hue < 70f -> "Yellow"
    hue < 95f -> "Lime"
    hue < 155f -> "Green"
    hue < 180f -> "Teal"
    hue < 200f -> "Cyan"
    hue < 250f -> "Blue"
    hue < 290f -> "Purple"
    hue < 330f -> "Magenta"
    hue < 345f -> "Pink"
    else -> "Red"
}

internal fun hueOf(argb: Int?): Float? = argb?.let { hslOf(it).hue }

private data class Hsl(val hue: Float?, val saturation: Float, val lightness: Float)

private fun hslOf(argb: Int): Hsl {
    val r = (argb shr 16 and 0xFF) / 255f
    val g = (argb shr 8 and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val high = max(r, max(g, b))
    val low = min(r, min(g, b))
    val delta = high - low
    val lightness = (high + low) / 2f
    val saturation = if (delta == 0f) 0f else delta / (1f - abs(2f * lightness - 1f))
    val hue = when {
        delta == 0f -> null
        high == r -> 60f * (((g - b) / delta) % 6f)
        high == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }?.let { (it + 360f) % 360f }
    return Hsl(hue = hue, saturation = saturation, lightness = lightness)
}

private fun relativeLuminance(argb: Int): Double {
    fun channel(shift: Int): Double {
        val raw = (argb shr shift and 0xFF) / 255.0
        return if (raw <= 0.03928) raw / 12.92 else ((raw + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}
