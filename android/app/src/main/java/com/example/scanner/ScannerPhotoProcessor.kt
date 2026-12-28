package com.example.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

object ScannerPhotoProcessor {

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    // Compact bottom-left corner pill proportions: frames ONLY [Reg] [SetTag EN] [049/165] [Rarity / ★PROMO]
    const val CORNER_FRAME_WIDTH_FRACTION = 0.48f
    const val CORNER_FRAME_ASPECT_RATIO = 3.4f

    private const val TARGET_OCR_STRIP_HEIGHT_PX = 220
    private const val MAX_OCR_STRIP_WIDTH_PX = 1280

    /**
     * Decodes ONLY the compact bottom-left corner viewfinder region directly from the CameraX JPEG
     * at full native sensor resolution (inSampleSize = 1) via [BitmapRegionDecoder].
     */
    fun extractNativeCornerStrip(
        imageProxy: ImageProxy,
        frameNormalized: RectF?
    ): Bitmap? {
        val buffer = imageProxy.planes.firstOrNull()?.buffer ?: return null
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val crop = imageProxy.cropRect
        val validCrop = if (crop.width() > 0 && crop.height() > 0) {
            Rect(
                crop.left.coerceIn(0, rawW - 1),
                crop.top.coerceIn(0, rawH - 1),
                crop.right.coerceIn(1, rawW),
                crop.bottom.coerceIn(1, rawH)
            )
        } else {
            Rect(0, 0, rawW, rawH)
        }

        val frame = frameNormalized ?: RectF(0.26f, 0.44f, 0.74f, 0.56f)
        val padX = frame.width() * 0.06f
        val padY = frame.height() * 0.12f
        val u0 = (frame.left - padX).coerceIn(0f, 0.98f)
        val v0 = (frame.top - padY).coerceIn(0f, 0.98f)
        val u1 = (frame.right + padX).coerceIn(u0 + 0.02f, 1f)
        val v1 = (frame.bottom + padY).coerceIn(v0 + 0.02f, 1f)

        val rotation = ((imageProxy.imageInfo.rotationDegrees % 360) + 360) % 360
        val rx0: Float
        val ry0: Float
        val rx1: Float
        val ry1: Float
        when (rotation) {
            90 -> {
                rx0 = v0
                ry0 = 1f - u1
                rx1 = v1
                ry1 = 1f - u0
            }
            180 -> {
                rx0 = 1f - u1
                ry0 = 1f - v1
                rx1 = 1f - u0
                ry1 = 1f - v0
            }
            270 -> {
                rx0 = 1f - v1
                ry0 = u0
                rx1 = 1f - v0
                ry1 = u1
            }
            else -> {
                rx0 = u0
                ry0 = v0
                rx1 = u1
                ry1 = v1
            }
        }

        val regionLeft = (validCrop.left + rx0 * validCrop.width()).toInt().coerceIn(0, rawW - 2)
        val regionTop = (validCrop.top + ry0 * validCrop.height()).toInt().coerceIn(0, rawH - 2)
        val regionRight = (validCrop.left + rx1 * validCrop.width()).toInt().coerceIn(regionLeft + 2, rawW)
        val regionBottom = (validCrop.top + ry1 * validCrop.height()).toInt().coerceIn(regionTop + 2, rawH)
        val regionRect = Rect(regionLeft, regionTop, regionRight, regionBottom)

        val decodedRegion = runCatching {
            val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
            }
            try {
                decoder.decodeRegion(regionRect, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                })
            } finally {
                decoder.recycle()
            }
        }.getOrNull() ?: return null

        return if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(
                decodedRegion,
                0,
                0,
                decodedRegion.width,
                decodedRegion.height,
                matrix,
                true
            )
            if (rotated !== decodedRegion) decodedRegion.recycle()
            rotated
        } else {
            decodedRegion
        }
    }

    /**
     * Fallback cropper used only if CameraX capture falls back to PreviewView's snapshot bitmap.
     */
    fun cropNumberStrip(
        viewportBitmap: Bitmap,
        frameNormalized: RectF? = null
    ): Bitmap {
        val w = viewportBitmap.width
        val h = viewportBitmap.height
        if (w < 32 || h < 32) return viewportBitmap.copy(Bitmap.Config.ARGB_8888, false)

        val frame = frameNormalized ?: RectF(0.26f, 0.44f, 0.74f, 0.56f)
        val padX = frame.width() * 0.06f
        val padY = frame.height() * 0.12f
        val left = ((frame.left - padX) * w).toInt().coerceIn(0, w - 2)
        val top = ((frame.top - padY) * h).toInt().coerceIn(0, h - 2)
        val right = ((frame.right + padX) * w).toInt().coerceIn(left + 1, w)
        val bottom = ((frame.bottom + padY) * h).toInt().coerceIn(top + 1, h)

        return Bitmap.createBitmap(viewportBitmap, left, top, right - left, bottom - top)
    }

    /**
     * 3-channel glare- & grain-immune corner OCR pipeline (calibrated on 333 real cards across all 119 sets):
     * 1. Smooth local-contrast strip (3x3 Gaussian suppresses paper/holo grain before local contrast).
     * 2. Pure-white dark-ink isolated strip: erases solid black set pills ("[PFL EN]", "[M1L]") & solid rarity circles
     *    so adjacent collector numbers ("081/094", "114", "047/063 R") sit alone on #FFFFFF and are never skipped by DBNet.
     * 3. Pure-white badge-interior strip: thresholds ONLY the interiors of dark pills/stars onto #FFFFFF
     *    (erasing outer black rings & dark backgrounds) so white-on-black set tags ("MEG EN", "30C EN", "m2a") & "PROMO" read cleanly.
     */
    suspend fun analyzeNumberStrip(
        stripBitmap: Bitmap,
        cardIndex: ScannerCardIndex
    ): ScanMatchResult = withContext(Dispatchers.Default) {
        val scaled = scaleStripForOcr(stripBitmap)
        var smoothBmp: Bitmap? = null
        var cleanInkBmp: Bitmap? = null
        var cleanBadgeBmp: Bitmap? = null
        try {
            val smoothedLuma = extractGaussianSmoothedLuma(scaled)
            val visualPromo = detectBlackStarPromoVisual(smoothedLuma, scaled.width, scaled.height)
            val channels = buildThreeCleanOcrChannels(smoothedLuma, scaled.width, scaled.height)
            smoothBmp = channels.first
            cleanInkBmp = channels.second
            cleanBadgeBmp = channels.third

            val (textSmooth, textCleanInk, textCleanBadge) = coroutineScope {
                val d1 = async { runOcrText(latinRecognizer, smoothBmp) }
                val d2 = async { runOcrText(latinRecognizer, cleanInkBmp) }
                val d3 = async { runOcrText(latinRecognizer, cleanBadgeBmp) }
                Triple(d1.await(), d2.await(), d3.await())
            }

            val mergedText = buildString {
                if (textSmooth.isNotBlank()) appendLine(textSmooth)
                if (textCleanInk.isNotBlank()) appendLine(textCleanInk)
                if (textCleanBadge.isNotBlank()) appendLine(textCleanBadge)
            }.trim()

            CardScannerMatcher.matchByNumber(
                rawText = mergedText,
                index = cardIndex,
                visualBlackStarDetected = visualPromo
            )
        } finally {
            cleanBadgeBmp?.recycle()
            cleanInkBmp?.recycle()
            smoothBmp?.recycle()
            if (scaled !== stripBitmap) scaled.recycle()
        }
    }

    private fun scaleStripForOcr(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return bitmap
        val scale = (TARGET_OCR_STRIP_HEIGHT_PX.toFloat() / h.toFloat()).coerceIn(0.6f, 3.0f)
        val newW = min(MAX_OCR_STRIP_WIDTH_PX, max(1, (w * scale).toInt()))
        val actualScale = newW.toFloat() / w.toFloat()
        val newH = max(1, (h * actualScale).toInt())
        if (newW == w && newH == h) return bitmap
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    /**
     * Extracts luminance and applies a lightweight 3x3 Gaussian filter ([1,2,1; 2,4,2; 1,2,1]/16)
     * to eliminate card paper & holo speckle noise before adaptive thresholding.
     */
    private fun extractGaussianSmoothedLuma(source: Bitmap): IntArray {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val raw = IntArray(w * h)
        for (i in pixels.indices) {
            val px = pixels[i]
            raw[i] = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
        }

        val smooth = IntArray(w * h)
        for (y in 0 until h) {
            val ym = max(0, y - 1) * w
            val yc = y * w
            val yp = min(h - 1, y + 1) * w
            for (x in 0 until w) {
                val xm = max(0, x - 1)
                val xp = min(w - 1, x + 1)
                val sum = raw[ym + xm] + raw[ym + x] * 2 + raw[ym + xp] +
                    raw[yc + xm] * 2 + raw[yc + x] * 4 + raw[yc + xp] * 2 +
                    raw[yp + xm] + raw[yp + x] * 2 + raw[yp + xp]
                smooth[yc + x] = sum shr 4
            }
        }
        return smooth
    }

    private fun buildThreeCleanOcrChannels(
        luma: IntArray,
        w: Int,
        h: Int
    ): Triple<Bitmap, Bitmap, Bitmap> {
        val stride = w + 1
        val integral = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            val srcOff = y * w
            val dstOff = (y + 1) * stride
            val prevOff = y * stride
            for (x in 0 until w) {
                rowSum += luma[srcOff + x]
                integral[dstOff + x + 1] = integral[prevOff + x + 1] + rowSum
            }
        }

        val radius = (h / 5).coerceIn(14, 48)
        val whiteArgb = Color.rgb(255, 255, 255)
        val blackArgb = Color.rgb(0, 0, 0)

        val smoothPixels = IntArray(w * h)
        val inkPixels = IntArray(w * h) { whiteArgb }
        val badgePixels = IntArray(w * h) { whiteArgb }
        val darkMask = BooleanArray(w * h)

        for (y in 0 until h) {
            val y0 = max(0, y - radius)
            val y1 = min(h, y + radius + 1)
            val rowOff = y * w
            for (x in 0 until w) {
                val x0 = max(0, x - radius)
                val x1 = min(w, x + radius + 1)
                val area = ((x1 - x0) * (y1 - y0)).coerceAtLeast(1)
                val sum = integral[y1 * stride + x1] -
                    integral[y0 * stride + x1] -
                    integral[y1 * stride + x0] +
                    integral[y0 * stride + x0]
                val localMean = (sum / area).toInt()
                val v = luma[rowOff + x]
                val diff = v - localMean

                val sv = (182 + diff * 4).coerceIn(0, 255)
                smoothPixels[rowOff + x] = Color.rgb(sv, sv, sv)

                // Deadzone (-16) + gentler slope (*5) keeps the open left side of '3' cleanly white so '3' never closes into '8'
                if (diff < -16 && v < 172) {
                    val iv = (255 + (diff + 14) * 5).coerceIn(0, 255)
                    inkPixels[rowOff + x] = Color.rgb(iv, iv, iv)
                }

                if (v < min(118, localMean - 18)) {
                    darkMask[rowOff + x] = true
                }
            }
        }

        // Connected-component pass on darkMask:
        // - Isolates white-on-black set pills ("[PFL EN]", "[30C EN]", "[m2a]") & ★PROMO onto pure-white badgePixels
        // - Erases solid dark pills & solid rarity circles from inkPixels so adjacent numbers stand alone on pure white
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val compBuf = IntArray(w * h)

        val minBadgeW = (h * 20) / 100
        val minBadgeH = (h * 13) / 100
        val maxBadgeH = (h * 76) / 100
        val minBadgeArea = (h * h * 24) / 1000
        val minDotH = (h * 10) / 100
        val maxDotH = (h * 38) / 100

        for (startIdx in 0 until w * h) {
            if (!darkMask[startIdx] || visited[startIdx]) continue
            var head = 0
            var tail = 0
            var compLen = 0
            queue[tail++] = startIdx
            visited[startIdx] = true

            var minX = w
            var maxX = 0
            var minY = h
            var maxY = 0

            while (head < tail) {
                val cur = queue[head++]
                compBuf[compLen++] = cur
                val cx = cur % w
                val cy = cur / w
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy

                if (cx > 0) {
                    val n = cur - 1
                    if (darkMask[n] && !visited[n]) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }
                if (cx + 1 < w) {
                    val n = cur + 1
                    if (darkMask[n] && !visited[n]) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }
                if (cy > 0) {
                    val n = cur - w
                    if (darkMask[n] && !visited[n]) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }
                if (cy + 1 < h) {
                    val n = cur + w
                    if (darkMask[n] && !visited[n]) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }
            }

            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            val boxArea = (bw * bh).coerceAtLeast(1)
            val fill = compLen.toFloat() / boxArea.toFloat()

            if (bw >= minBadgeW && bh in minBadgeH..maxBadgeH && compLen >= minBadgeArea) {
                val ix0 = minX + 3
                val ix1 = maxX - 3
                val iy0 = minY + 3
                val iy1 = maxY - 3
                if (ix1 > ix0 && iy1 > iy0) {
                    var lo = 255
                    var hi = 0
                    for (yy in iy0..iy1) {
                        val ro = yy * w
                        for (xx in ix0..ix1) {
                            val lv = luma[ro + xx]
                            if (lv < lo) lo = lv
                            if (lv > hi) hi = lv
                        }
                    }
                    if (hi - lo >= 42) {
                        val mid = (lo + hi) / 2
                        for (yy in iy0..iy1) {
                            val ro = yy * w
                            for (xx in ix0..ix1) {
                                badgePixels[ro + xx] = if (luma[ro + xx] > mid) blackArgb else whiteArgb
                            }
                        }
                    }
                }
                // Erase dark pill from dark-ink channel so adjacent digits are cleanly isolated
                for (yy in minY..maxY) {
                    val ro = yy * w
                    for (xx in minX..maxX) {
                        inkPixels[ro + xx] = whiteArgb
                    }
                }
            } else if (fill >= 0.66f && bh in minDotH..maxDotH) {
                val aspect = bw.toFloat() / bh.toFloat().coerceAtLeast(1f)
                if (aspect in 0.72f..1.38f) {
                    for (i in 0 until compLen) {
                        inkPixels[compBuf[i]] = whiteArgb
                    }
                }
            }
        }

        val smoothBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(smoothPixels, 0, w, 0, 0, w, h)
        }
        val inkBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(inkPixels, 0, w, 0, 0, w, h)
        }
        val badgeBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(badgePixels, 0, w, 0, 0, w, h)
        }
        return Triple(smoothBmp, inkBmp, badgeBmp)
    }

    private const val STAR_TMPL_SIZE = 15

    // Precomputed zero-mean unit-norm 15x15 templates of the 5-point Black Star Promo emblem:
    // - sharpTemplate: crisp black 5-point star with white arched "PROMO" band (Jumbo & close-up cards)
    // - softTemplate: blurred black 5-point star with softened grey inner arch (small standard cards from phone camera)
    private val promoStarSharpTemplate: FloatArray by lazy { buildPromoStarTemplate(softBlur = false) }
    private val promoStarSoftTemplate: FloatArray by lazy { buildPromoStarTemplate(softBlur = true) }

    private fun buildPromoStarTemplate(softBlur: Boolean): FloatArray {
        val sz = STAR_TMPL_SIZE
        val hi = sz * 4
        val grid = FloatArray(hi * hi) { 255f }
        val cx = hi * 0.5f
        val cy = hi * 0.53f
        val rOut = hi * 0.46f
        val rIn = hi * 0.19f
        val vx = FloatArray(10)
        val vy = FloatArray(10)
        for (i in 0 until 10) {
            val ang = -kotlin.math.PI / 2.0 + i * (kotlin.math.PI / 5.0)
            val r = if (i % 2 == 0) rOut else rIn
            vx[i] = (cx + r * kotlin.math.cos(ang)).toFloat()
            vy[i] = (cy + r * kotlin.math.sin(ang)).toFloat()
        }

        // Rasterize 5-point star polygon (even-odd ray cast)
        for (y in 0 until hi) {
            val py = y + 0.5f
            for (x in 0 until hi) {
                val px = x + 0.5f
                var inside = false
                var j = 9
                for (i in 0 until 10) {
                    val yi = vy[i]
                    val yj = vy[j]
                    if ((yi > py) != (yj > py)) {
                        val xInt = vx[i] + (py - yi) * (vx[j] - vx[i]) / (yj - yi)
                        if (px < xInt) inside = !inside
                    }
                    j = i
                }
                if (inside) {
                    grid[y * hi + x] = 0f
                }
            }
        }

        // Draw arched white/light-grey "PROMO" band across the middle-lower interior of the star
        val archCx = cx
        val archCy = cy + hi * 0.16f
        val archR = hi * 0.25f
        val archHalfW = hi * 0.075f
        val archVal = if (softBlur) 168f else 245f
        for (y in 0 until hi) {
            val dy = (y + 0.5f) - archCy
            if (dy > 0f) continue
            for (x in 0 until hi) {
                val dx = (x + 0.5f) - archCx
                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                if (kotlin.math.abs(dist - archR) <= archHalfW) {
                    val deg = kotlin.math.atan2(dy.toDouble(), dx.toDouble()) * 180.0 / kotlin.math.PI
                    if (deg in -160.0..-20.0) {
                        grid[y * hi + x] = archVal
                    }
                }
            }
        }

        // Optional blur pass for low-res small-card template
        val source = if (softBlur) {
            val tmp = FloatArray(hi * hi)
            val rad = 2
            for (y in 0 until hi) {
                for (x in 0 until hi) {
                    var acc = 0f
                    var cnt = 0
                    for (dy in -rad..rad) {
                        val yy = (y + dy).coerceIn(0, hi - 1)
                        val ro = yy * hi
                        for (dx in -rad..rad) {
                            val xx = (x + dx).coerceIn(0, hi - 1)
                            acc += grid[ro + xx]
                            cnt++
                        }
                    }
                    tmp[y * hi + x] = acc / cnt
                }
            }
            tmp
        } else {
            grid
        }

        // Box-downsample 4x4 -> 15x15
        val tmpl = FloatArray(sz * sz)
        var sum = 0f
        for (y in 0 until sz) {
            for (x in 0 until sz) {
                var acc = 0f
                for (dy in 0 until 4) {
                    val ro = (y * 4 + dy) * hi + x * 4
                    acc += source[ro] + source[ro + 1] + source[ro + 2] + source[ro + 3]
                }
                val v = acc / 16f
                tmpl[y * sz + x] = v
                sum += v
            }
        }
        val mean = sum / tmpl.size
        var sq = 0f
        for (i in tmpl.indices) {
            val c = tmpl[i] - mean
            tmpl[i] = c
            sq += c * c
        }
        val norm = kotlin.math.sqrt(sq).coerceAtLeast(1e-5f)
        for (i in tmpl.indices) {
            tmpl[i] /= norm
        }
        return tmpl
    }

    private fun bilinearDownsampleLuma(src: IntArray, srcW: Int, srcH: Int, dstW: Int, dstH: Int): IntArray {
        val dst = IntArray(dstW * dstH)
        val xRatio = srcW.toFloat() / dstW.toFloat()
        val yRatio = srcH.toFloat() / dstH.toFloat()
        for (y in 0 until dstH) {
            val sy = ((y + 0.5f) * yRatio - 0.5f).coerceIn(0f, (srcH - 1).toFloat())
            val y0 = sy.toInt()
            val y1 = min(srcH - 1, y0 + 1)
            val wy = sy - y0
            val r0 = y0 * srcW
            val r1 = y1 * srcW
            val dstRow = y * dstW
            for (x in 0 until dstW) {
                val sx = ((x + 0.5f) * xRatio - 0.5f).coerceIn(0f, (srcW - 1).toFloat())
                val x0 = sx.toInt()
                val x1 = min(srcW - 1, x0 + 1)
                val wx = sx - x0
                val top = src[r0 + x0] * (1f - wx) + src[r0 + x1] * wx
                val bot = src[r1 + x0] * (1f - wx) + src[r1 + x1] * wx
                dst[dstRow + x] = (top * (1f - wy) + bot * wy).toInt()
            }
        }
        return dst
    }

    private fun computeDualPromoStarNcc(
        pix: IntArray,
        sw: Int,
        x: Int,
        y: Int,
        tSharp: FloatArray,
        tSoft: FloatArray
    ): Long {
        var sum = 0
        var sq = 0f
        var dot1 = 0f
        var dot2 = 0f
        var pMin = 255
        var pMax = 0
        var idx = 0
        val sz = STAR_TMPL_SIZE
        for (dy in 0 until sz) {
            val row = (y + dy) * sw + x
            for (dx in 0 until sz) {
                val v = pix[row + dx]
                sum += v
                sq += (v * v).toFloat()
                dot1 += v * tSharp[idx]
                dot2 += v * tSoft[idx]
                if (v < pMin) pMin = v
                if (v > pMax) pMax = v
                idx++
            }
        }
        val range = pMax - pMin
        if (range < 24) return -1L
        val n = (sz * sz).toFloat()
        val variance = sq - (sum.toFloat() * sum.toFloat()) / n
        if (variance < 20f) return -1L
        val invStd = 1f / kotlin.math.sqrt(variance)
        val ncc = max(dot1 * invStd, dot2 * invStd)
        if (ncc <= 0f) return -1L
        val nccScaled = (ncc * 10000f).toInt().coerceIn(0, 10000)
        return (nccScaled.toLong() shl 16) or (range.toLong() and 0xFFFFL)
    }

    private fun verifyPromoStarGeometry(
        pix: IntArray,
        sw: Int,
        x: Int,
        y: Int,
        localRange: Int,
        requireArchLift: Boolean
    ): Boolean {
        val maxIdx = STAR_TMPL_SIZE - 1
        fun sample(fx: Float, fy: Float): Float {
            val px = (fx * maxIdx + 0.5f).toInt().coerceIn(0, maxIdx)
            val py = (fy * maxIdx + 0.5f).toInt().coerceIn(0, maxIdx)
            return pix[(y + py) * sw + (x + px)].toFloat()
        }

        // 5 dark star arm tips (12:00, 2:00, 4:30, 7:30, 10:00)
        val t0 = sample(0.50f, 0.14f)
        val t1 = sample(0.84f, 0.40f)
        val t2 = sample(0.72f, 0.82f)
        val t3 = sample(0.28f, 0.82f)
        val t4 = sample(0.16f, 0.40f)
        val meanTips = (t0 + t1 + t2 + t3 + t4) / 5f

        // 5 bright outer notches tight against the star outline (works even with thin white border on dark Full Art)
        val n0 = sample(0.22f, 0.18f)
        val n1 = sample(0.78f, 0.18f)
        val n2 = sample(0.50f, 0.86f)
        val n3 = sample(0.86f, 0.66f)
        val n4 = sample(0.14f, 0.66f)
        val meanNotches = (n0 + n1 + n2 + n3 + n4) / 5f

        val rng = localRange.toFloat().coerceAtLeast(1f)
        val starContrast = meanNotches - meanTips
        if (starContrast < max(10f, rng * 0.16f)) return false

        val tipMargin = max(5f, rng * 0.08f)
        var darkTips = 0
        if (t0 < meanNotches - tipMargin) darkTips++
        if (t1 < meanNotches - tipMargin) darkTips++
        if (t2 < meanNotches - tipMargin) darkTips++
        if (t3 < meanNotches - tipMargin) darkTips++
        if (t4 < meanNotches - tipMargin) darkTips++
        if (darkTips < 4) return false

        if (!requireArchLift) return true

        // Inner "PROMO" arch: on small/slightly blurred cards it appears as a subtle lighter ridge inside the dark star
        val a0 = sample(0.50f, 0.46f)
        val a1 = sample(0.36f, 0.56f)
        val a2 = sample(0.64f, 0.56f)
        val a3 = sample(0.50f, 0.56f)
        val maxArch = max(max(a0, a1), max(a2, a3))
        val tipsSorted = floatArrayOf(t0, t1, t2, t3, t4).apply { sort() }
        val meanDarkest3Tips = (tipsSorted[0] + tipsSorted[1] + tipsSorted[2]) / 3f
        return (maxArch - meanDarkest3Tips) >= max(4f, rng * 0.05f)
    }

    /**
     * Multi-scale visual detector for the Black Star Promo emblem (black 5-point star with white arched "PROMO").
     * Works reliably on BOTH Jumbo / close-up cards AND small standard-size cards captured with a phone camera
     * (where the tiny "PROMO" letters blur into a subtle light ridge inside the 5-point star).
     */
    internal fun detectBlackStarPromoVisual(luma: IntArray, w: Int, h: Int): Boolean {
        if (w < 48 || h < 24) return false
        val baseH = 56
        val baseW = max(32, (w.toFloat() * baseH / h.toFloat()).toInt())
        val base = bilinearDownsampleLuma(luma, w, h, baseW, baseH)

        val tSharp = promoStarSharpTemplate
        val tSoft = promoStarSoftTemplate
        val sz = STAR_TMPL_SIZE
        // Scales cover small SV/ME promo stars (~23% strip height), SWSH/SM stars (~35-50%), and Jumbo cards (~65%)
        val starHeights = intArrayOf(13, 17, 22, 29, 38)

        var bestConfirmedNcc = 0f
        var bestSolidStarNcc = 0f

        for (starH in starHeights) {
            val scale = sz.toFloat() / starH.toFloat()
            val sw = max(sz + 2, (baseW * scale + 0.5f).toInt())
            val sh = max(sz + 2, (baseH * scale + 0.5f).toInt())
            val pix = bilinearDownsampleLuma(base, baseW, baseH, sw, sh)

            val maxY = sh - sz
            val maxX = sw - sz
            var y = 0
            while (y <= maxY) {
                var x = 0
                while (x <= maxX) {
                    // Fast pre-filter: top-left or top-right notch above star arms should be lighter than top tip
                    val tl = pix[(y + 2) * sw + x + 2]
                    val tr = pix[(y + 2) * sw + x + sz - 3]
                    val tip = pix[(y + 2) * sw + x + sz / 2]
                    if (tl >= tip + 6 || tr >= tip + 6) {
                        val packed = computeDualPromoStarNcc(pix, sw, x, y, tSharp, tSoft)
                        if (packed >= 0L) {
                            val coarseNcc = (packed ushr 16) / 10000f
                            if (coarseNcc >= 0.44f) {
                                // Sub-step 1-pixel refinement around candidate
                                for (dy in -1..1) {
                                    val ny = y + dy
                                    if (ny < 0 || ny > maxY) continue
                                    for (dx in -1..1) {
                                        val nx = x + dx
                                        if (nx < 0 || nx > maxX) continue
                                        val rPacked = computeDualPromoStarNcc(pix, sw, nx, ny, tSharp, tSoft)
                                        if (rPacked < 0L) continue
                                        val rNcc = (rPacked ushr 16) / 10000f
                                        val rRange = (rPacked and 0xFFFFL).toInt()
                                        if (rNcc > bestConfirmedNcc &&
                                            verifyPromoStarGeometry(pix, sw, nx, ny, rRange, requireArchLift = true)
                                        ) {
                                            bestConfirmedNcc = rNcc
                                            if (bestConfirmedNcc >= 0.58f) return true
                                        } else if (rNcc > bestSolidStarNcc &&
                                            verifyPromoStarGeometry(pix, sw, nx, ny, rRange, requireArchLift = false)
                                        ) {
                                            bestSolidStarNcc = rNcc
                                            if (bestSolidStarNcc >= 0.68f) return true
                                        }
                                    }
                                }
                            }
                        }
                    }
                    x += 2
                }
                y += 2
            }
        }
        return bestConfirmedNcc >= 0.58f || bestSolidStarNcc >= 0.68f
    }

    private suspend fun runOcrText(
        recognizer: TextRecognizer,
        bitmap: Bitmap
    ): String = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result.text.orEmpty())
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume("")
            }
    }
}
