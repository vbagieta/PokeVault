package com.example.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File
import kotlin.math.abs

data class VisualFingerprint(
    val artDHash: Long,
    val fullDHash: Long,
    val colorSignature: Long
)

object CardVisualHasher {

    // Standard Pokémon card artwork region (normalized 0..1)
    private const val ART_LEFT = 0.08f
    private const val ART_TOP = 0.12f
    private const val ART_RIGHT = 0.92f
    private const val ART_BOTTOM = 0.56f

    // Inner full card region (trimmed borders to resist framing jitter)
    private const val FULL_LEFT = 0.05f
    private const val FULL_TOP = 0.05f
    private const val FULL_RIGHT = 0.95f
    private const val FULL_BOTTOM = 0.95f

    fun computeFingerprint(cardBitmap: Bitmap): VisualFingerprint {
        val artCrop = cropNormalized(cardBitmap, ART_LEFT, ART_TOP, ART_RIGHT, ART_BOTTOM)
        val fullCrop = cropNormalized(cardBitmap, FULL_LEFT, FULL_TOP, FULL_RIGHT, FULL_BOTTOM)

        val artDHash = computeDHash(artCrop)
        val fullDHash = computeDHash(fullCrop)
        val colorSig = computeColorSignature(artCrop)

        if (artCrop !== cardBitmap) artCrop.recycle()
        if (fullCrop !== cardBitmap) fullCrop.recycle()

        return VisualFingerprint(
            artDHash = artDHash,
            fullDHash = fullDHash,
            colorSignature = colorSig
        )
    }

    fun hashLocalImageFile(pathOrUri: String?): VisualFingerprint? {
        if (pathOrUri.isNullOrBlank()) return null
        val path = pathOrUri.removePrefix("file://")
        val file = File(path)
        if (!file.exists() || !file.isFile) return null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        val w = boundsOpts.outWidth
        val h = boundsOpts.outHeight
        if (w <= 0 || h <= 0) return null

        var sampleSize = 1
        while (w / (sampleSize * 2) >= 128 && h / (sampleSize * 2) >= 128) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        return try {
            computeFingerprint(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * 64-bit difference hash (dHash): scales to 9x8 and compares adjacent horizontal luminance.
     */
    fun computeDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        return try {
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                var prevLuma = pixelLuma(scaled.getPixel(0, y))
                for (x in 1 until 9) {
                    val luma = pixelLuma(scaled.getPixel(x, y))
                    if (luma > prevLuma) {
                        hash = hash or (1L shl bit)
                    }
                    prevLuma = luma
                    bit++
                }
            }
            hash
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    /**
     * Compact 64-bit color signature: 4x4 grid, 4 bits per cell (2 bits R-G, 2 bits B-Luma / hue bucket)
     * plus overall 3x2-bit dominant RGB quantized into 16 nibbles.
     */
    fun computeColorSignature(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 4, 4, true)
        return try {
            var sig = 0L
            var shift = 0
            for (y in 0 until 4) {
                for (x in 0 until 4) {
                    val px = scaled.getPixel(x, y)
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    // Quantize RGB into 4-bit nibble: 1 bit bright + 1 bit R>G + 1 bit G>B + 1 bit R>B
                    val luma = (r * 299 + g * 587 + b * 114) / 1000
                    var nibble = 0L
                    if (luma >= 128) nibble = nibble or 1L
                    if (r >= g) nibble = nibble or 2L
                    if (g >= b) nibble = nibble or 4L
                    if (r >= b) nibble = nibble or 8L
                    sig = sig or (nibble shl shift)
                    shift += 4
                }
            }
            sig
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun colorDistance(a: Long, b: Long): Int {
        var diff = 0
        for (i in 0 until 16) {
            val shift = i * 4
            val na = (a ushr shift) and 0xFL
            val nb = (b ushr shift) and 0xFL
            diff += java.lang.Long.bitCount(na xor nb)
        }
        return diff
    }

    fun cropNormalized(
        bitmap: Bitmap,
        leftFraction: Float,
        topFraction: Float,
        rightFraction: Float,
        bottomFraction: Float
    ): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val left = (w * leftFraction).toInt().coerceIn(0, (w - 1).coerceAtLeast(0))
        val top = (h * topFraction).toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
        val right = (w * rightFraction).toInt().coerceIn(left + 1, w)
        val bottom = (h * bottomFraction).toInt().coerceIn(top + 1, h)
        val cropW = (right - left).coerceAtLeast(1)
        val cropH = (bottom - top).coerceAtLeast(1)
        return Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
    }

    private fun pixelLuma(px: Int): Int {
        val r = Color.red(px)
        val g = Color.green(px)
        val b = Color.blue(px)
        return (r * 299 + g * 587 + b * 114) / 1000
    }
}
