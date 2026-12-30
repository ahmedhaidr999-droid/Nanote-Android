package com.nanote.core.util

/** Hex color helpers ("#RRGGBB" strings) + rgb24 handling for the NINK codec. */
object HexColor {
    private val HEX = "0123456789ABCDEF".toCharArray()

    fun hexToRgb24(hex: String): Int {
        val h = hex.removePrefix("#")
        val v = if (h.length >= 6) h.substring(0, 6).toInt(16) else if (h.length == 3) {
            ((h[0].digitToInt(16) * 17) shl 16) or ((h[1].digitToInt(16) * 17) shl 8) or (h[2].digitToInt(16) * 17)
        } else 0
        return v and 0xFFFFFF
    }

    /** Web format: `#${rgb.toString(16).padStart(6, '0')}` — always 6 lowercase hex digits. */
    fun rgb24ToHex(rgb: Int): String {
        val v = rgb and 0xFFFFFF
        return "#" + v.toString(16).padStart(6, '0')
    }

    fun clamp01(v: Double): Double = if (v < 0.0) 0.0 else if (v > 1.0) 1.0 else v
}
