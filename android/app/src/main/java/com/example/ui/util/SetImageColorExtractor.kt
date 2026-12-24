package com.example.ui.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import android.graphics.Color as AndroidColor

object SetImageColorExtractor {

    private const val NO_ACCENT_SENTINEL = -1
    private val cache = LruCache<String, Int>(160)

    fun getCachedColor(cacheKey: String): Color? {
        val cached = cache.get(cacheKey) ?: return null
        return if (cached == NO_ACCENT_SENTINEL) null else Color(cached)
    }

    suspend fun extractDominantAccentColor(
        cacheKey: String,
        drawable: Drawable
    ): Color? {
        cache.get(cacheKey)?.let { cached ->
            return if (cached == NO_ACCENT_SENTINEL) null else Color(cached)
        }

        val argb = withContext(Dispatchers.Default) {
            runCatching {
                val sampleSize = 24
                val bitmap = Bitmap.createBitmap(sampleSize, sampleSize, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(bitmap)
                    if (drawable is BitmapDrawable &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        drawable.bitmap?.config == Bitmap.Config.HARDWARE
                    ) {
                        val soft = drawable.bitmap.copy(Bitmap.Config.ARGB_8888, false)
                        if (soft != null) {
                            canvas.drawBitmap(
                                soft,
                                null,
                                android.graphics.Rect(0, 0, sampleSize, sampleSize),
                                null
                            )
                            soft.recycle()
                        }
                    } else {
                        val prevBounds = android.graphics.Rect(drawable.bounds)
                        drawable.setBounds(0, 0, sampleSize, sampleSize)
                        drawable.draw(canvas)
                        drawable.bounds = prevBounds
                    }

                    val pixels = IntArray(sampleSize * sampleSize)
                    bitmap.getPixels(pixels, 0, sampleSize, 0, 0, sampleSize, sampleSize)
                    pickDominantAccentArgb(pixels)
                } finally {
                    bitmap.recycle()
                }
            }.getOrNull()
        }

        cache.put(cacheKey, argb ?: NO_ACCENT_SENTINEL)
        return argb?.let { Color(it) }
    }

    internal fun pickDominantAccentArgb(pixels: IntArray): Int? {
        val bucketCount = 24
        val bucketWeights = FloatArray(bucketCount)
        val bucketR = FloatArray(bucketCount)
        val bucketG = FloatArray(bucketCount)
        val bucketB = FloatArray(bucketCount)
        val hsv = FloatArray(3)

        var totalQualifiedWeight = 0f
        for (px in pixels) {
            val alpha = AndroidColor.alpha(px)
            if (alpha < 100) continue

            AndroidColor.colorToHSV(px, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            // Skip near-black, near-white, and dull gray areas typical of outlines & text
            if (value < 0.16f || sat < 0.22f) continue

            val hueBucket = ((hsv[0] / 360f) * bucketCount).toInt().coerceIn(0, bucketCount - 1)
            val weight = (alpha / 255f) * (0.4f + sat * 1.8f) * (0.45f + value * 0.7f)

            bucketWeights[hueBucket] += weight
            bucketR[hueBucket] += AndroidColor.red(px) * weight
            bucketG[hueBucket] += AndroidColor.green(px) * weight
            bucketB[hueBucket] += AndroidColor.blue(px) * weight
            totalQualifiedWeight += weight
        }

        if (totalQualifiedWeight <= 0f) return null

        var bestBucket = 0
        var bestWeight = -1f
        for (i in 0 until bucketCount) {
            if (bucketWeights[i] > bestWeight) {
                bestWeight = bucketWeights[i]
                bestBucket = i
            }
        }
        if (bestWeight <= 0f) return null

        val avgR = (bucketR[bestBucket] / bestWeight).roundToInt().coerceIn(0, 255)
        val avgG = (bucketG[bestBucket] / bestWeight).roundToInt().coerceIn(0, 255)
        val avgB = (bucketB[bestBucket] / bestWeight).roundToInt().coerceIn(0, 255)

        val finalHsv = FloatArray(3)
        AndroidColor.RGBToHSV(avgR, avgG, avgB, finalHsv)
        finalHsv[1] = finalHsv[1].coerceIn(0.48f, 0.90f)
        finalHsv[2] = finalHsv[2].coerceIn(0.58f, 0.86f)
        return AndroidColor.HSVToColor(finalHsv)
    }
}
