package com.example.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import androidx.camera.core.ImageProxy
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CardVisualHashEntity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class CapturedCardResult(
    val previewBitmap: Bitmap,
    val detectedCardBitmap: Bitmap
)

object ScannerPhotoProcessor {

    // Cached ML Kit recognizers to avoid cold-start overhead on every capture
    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val jpRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }

    // Standard Pokémon card aspect ratio (63mm x 88mm)
    const val CARD_ASPECT_RATIO = 63f / 88f
    const val FRAME_WIDTH_FRACTION = 0.74f

    /**
     * Converts a CameraX JPEG ImageProxy into an upright Bitmap matching the PreviewView viewport
     * (honoring ImageProxy.cropRect set by UseCaseGroup ViewPort).
     */
    fun imageProxyToViewportBitmap(imageProxy: ImageProxy): Bitmap? {
        val buffer = imageProxy.planes.firstOrNull()?.buffer ?: return null
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val crop = imageProxy.cropRect
        val croppedRaw = if (
            crop.width() > 0 && crop.height() > 0 &&
            crop.left >= 0 && crop.top >= 0 &&
            crop.right <= rawBitmap.width && crop.bottom <= rawBitmap.height &&
            (crop.width() < rawBitmap.width || crop.height() < rawBitmap.height)
        ) {
            val sub = Bitmap.createBitmap(rawBitmap, crop.left, crop.top, crop.width(), crop.height())
            if (sub !== rawBitmap) rawBitmap.recycle()
            sub
        } else {
            rawBitmap
        }

        val rotation = imageProxy.imageInfo.rotationDegrees
        return if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(croppedRaw, 0, 0, croppedRaw.width, croppedRaw.height, matrix, true)
            if (rotated !== croppedRaw) croppedRaw.recycle()
            rotated
        } else {
            croppedRaw
        }
    }

    /**
     * Automatically detects the Pokémon card's outer borders inside the viewport image around the
     * viewfinder frame, fitting a 63:88 card rectangle via edge-energy projection.
     * Falls back to the exact viewfinder frame if edges are weak/ambiguous.
     */
    fun detectAndCropCard(
        viewportBitmap: Bitmap,
        frameNormalized: RectF? = null
    ): Bitmap {
        val w = viewportBitmap.width
        val h = viewportBitmap.height
        if (w < 64 || h < 64) return viewportBitmap.copy(Bitmap.Config.ARGB_8888, false)

        // Default viewfinder rect in normalized viewport coordinates
        val baseFrame = frameNormalized ?: run {
            val fw = FRAME_WIDTH_FRACTION
            val fh = min((fw * w / CARD_ASPECT_RATIO) / h, 0.66f)
            val adjFw = (fh * h * CARD_ASPECT_RATIO) / w
            RectF(
                (1f - adjFw) / 2f,
                (1f - fh) / 2f,
                (1f + adjFw) / 2f,
                (1f + fh) / 2f
            )
        }

        // Expand search window by 16% around the guide frame so imperfect alignment still gets caught
        val padX = baseFrame.width() * 0.16f
        val padY = baseFrame.height() * 0.16f
        val searchLeft = ((baseFrame.left - padX) * w).toInt().coerceIn(0, w - 1)
        val searchTop = ((baseFrame.top - padY) * h).toInt().coerceIn(0, h - 1)
        val searchRight = ((baseFrame.right + padX) * w).toInt().coerceIn(searchLeft + 1, w)
        val searchBottom = ((baseFrame.bottom + padY) * h).toInt().coerceIn(searchTop + 1, h)

        val searchW = searchRight - searchLeft
        val searchH = searchBottom - searchTop
        val searchCrop = Bitmap.createBitmap(viewportBitmap, searchLeft, searchTop, searchW, searchH)

        val detectedLocalRect = try {
            findBestCardRectInSearchBitmap(searchCrop)
        } finally {
            searchCrop.recycle()
        }

        val finalLeft: Int
        val finalTop: Int
        val finalW: Int
        val finalH: Int

        if (detectedLocalRect != null) {
            finalLeft = (searchLeft + detectedLocalRect.left * searchW).toInt().coerceIn(0, w - 2)
            finalTop = (searchTop + detectedLocalRect.top * searchH).toInt().coerceIn(0, h - 2)
            val finalRight = (searchLeft + detectedLocalRect.right * searchW).toInt().coerceIn(finalLeft + 1, w)
            val finalBottom = (searchTop + detectedLocalRect.bottom * searchH).toInt().coerceIn(finalTop + 1, h)
            finalW = (finalRight - finalLeft).coerceAtLeast(1)
            finalH = (finalBottom - finalTop).coerceAtLeast(1)
        } else {
            finalLeft = (baseFrame.left * w).toInt().coerceIn(0, w - 2)
            finalTop = (baseFrame.top * h).toInt().coerceIn(0, h - 2)
            val finalRight = (baseFrame.right * w).toInt().coerceIn(finalLeft + 1, w)
            val finalBottom = (baseFrame.bottom * h).toInt().coerceIn(finalTop + 1, h)
            finalW = (finalRight - finalLeft).coerceAtLeast(1)
            finalH = (finalBottom - finalTop).coerceAtLeast(1)
        }

        return Bitmap.createBitmap(viewportBitmap, finalLeft, finalTop, finalW, finalH)
    }

    /**
     * Downscales search window to ~160px wide, computes Sobel horizontal/vertical gradient maps,
     * and searches for the highest-scoring rectangle matching a Pokémon card's 63:88 aspect ratio.
     */
    private fun findBestCardRectInSearchBitmap(searchBitmap: Bitmap): RectF? {
        val targetW = 160
        val targetH = ((searchBitmap.height.toFloat() / searchBitmap.width.coerceAtLeast(1)) * targetW)
            .toInt()
            .coerceIn(80, 320)
        val small = Bitmap.createScaledBitmap(searchBitmap, targetW, targetH, true)

        return try {
            val pixels = IntArray(targetW * targetH)
            small.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
            val luma = IntArray(targetW * targetH)
            for (i in pixels.indices) {
                val px = pixels[i]
                luma[i] = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
            }

            // Compute vertical edge strength (for left/right card borders) & horizontal edge strength (for top/bottom)
            val gx = FloatArray(targetW * targetH)
            val gy = FloatArray(targetW * targetH)
            for (y in 1 until targetH - 1) {
                val rowOff = y * targetW
                val prevOff = (y - 1) * targetW
                val nextOff = (y + 1) * targetW
                for (x in 1 until targetW - 1) {
                    val dx = -luma[prevOff + x - 1] + luma[prevOff + x + 1] -
                        2 * luma[rowOff + x - 1] + 2 * luma[rowOff + x + 1] -
                        luma[nextOff + x - 1] + luma[nextOff + x + 1]
                    val dy = -luma[prevOff + x - 1] - 2 * luma[prevOff + x] - luma[prevOff + x + 1] +
                        luma[nextOff + x - 1] + 2 * luma[nextOff + x] + luma[nextOff + x + 1]
                    gx[rowOff + x] = abs(dx).toFloat()
                    gy[rowOff + x] = abs(dy).toFloat()
                }
            }

            // Prefix sums for O(1) edge line integrals
            // colPrefixGx[x][y] = sum of gx along column x from 0..y
            val colPrefix = Array(targetW) { FloatArray(targetH + 1) }
            for (x in 0 until targetW) {
                var acc = 0f
                for (y in 0 until targetH) {
                    acc += gx[y * targetW + x]
                    colPrefix[x][y + 1] = acc
                }
            }
            // rowPrefixGy[y][x] = sum of gy along row y from 0..x
            val rowPrefix = Array(targetH) { FloatArray(targetW + 1) }
            for (y in 0 until targetH) {
                var acc = 0f
                val rowOff = y * targetW
                for (x in 0 until targetW) {
                    acc += gy[rowOff + x]
                    rowPrefix[y][x + 1] = acc
                }
            }

            // Constrain to realistic outer card sizes (68%..97% of search window) so we never lock onto inner artwork box
            val minCardW = (targetW * 0.68f).toInt()
            val maxCardW = (targetW * 0.97f).toInt()
            val step = 4

            var bestScore = 0f
            var bestRect: RectF? = null

            val centerX = targetW / 2f
            val centerY = targetH / 2f

            var candW = minCardW
            while (candW <= maxCardW) {
                val candH = (candW / CARD_ASPECT_RATIO).toInt()
                if (candH in (targetH * 0.48f).toInt()..(targetH * 0.96f).toInt()) {
                    val maxX = targetW - candW - 2
                    val maxY = targetH - candH - 2
                    var x1 = 2
                    while (x1 <= maxX) {
                        val x2 = x1 + candW
                        var y1 = 2
                        while (y1 <= maxY) {
                            val y2 = y1 + candH

                            // Average gradient along the 4 edges (3px band for robustness)
                            val leftEdge = (
                                (colPrefix[x1][y2] - colPrefix[x1][y1]) +
                                    (colPrefix[(x1 + 1).coerceAtMost(targetW - 1)][y2] - colPrefix[(x1 + 1).coerceAtMost(targetW - 1)][y1])
                                ) / (2f * candH)
                            val rightEdge = (
                                (colPrefix[x2][y2] - colPrefix[x2][y1]) +
                                    (colPrefix[(x2 - 1).coerceAtLeast(0)][y2] - colPrefix[(x2 - 1).coerceAtLeast(0)][y1])
                                ) / (2f * candH)
                            val topEdge = (
                                (rowPrefix[y1][x2] - rowPrefix[y1][x1]) +
                                    (rowPrefix[(y1 + 1).coerceAtMost(targetH - 1)][x2] - rowPrefix[(y1 + 1).coerceAtMost(targetH - 1)][x1])
                                ) / (2f * candW)
                            val bottomEdge = (
                                (rowPrefix[y2][x2] - rowPrefix[y2][x1]) +
                                    (rowPrefix[(y2 - 1).coerceAtLeast(0)][x2] - rowPrefix[(y2 - 1).coerceAtLeast(0)][x1])
                                ) / (2f * candW)

                            // Require all 4 edges to have some response (min-weighted bonus)
                            val minEdge = min(min(leftEdge, rightEdge), min(topEdge, bottomEdge))
                            val avgEdge = (leftEdge + rightEdge + topEdge + bottomEdge) / 4f

                            // Gentle centering prior so we don't lock onto random background lines
                            val cx = (x1 + x2) / 2f
                            val cy = (y1 + y2) / 2f
                            val distNorm = (abs(cx - centerX) / targetW) + (abs(cy - centerY) / targetH)
                            val centerWeight = (1f - distNorm * 0.35f).coerceAtLeast(0.65f)

                            val score = (avgEdge + minEdge * 0.5f) * centerWeight
                            if (score > bestScore) {
                                bestScore = score
                                bestRect = RectF(
                                    x1.toFloat() / targetW,
                                    y1.toFloat() / targetH,
                                    x2.toFloat() / targetW,
                                    y2.toFloat() / targetH
                                )
                            }
                            y1 += step
                        }
                        x1 += step
                    }
                }
                candW += 6
            }

            // Require minimum edge contrast; otherwise fall back to guide frame.
            // Expand detected rect slightly (2.5%) so top name & bottom collector number are never clipped.
            if (bestScore >= 46f && bestRect != null) {
                val padW = bestRect.width() * 0.025f
                val padH = bestRect.height() * 0.025f
                RectF(
                    (bestRect.left - padW).coerceIn(0f, 0.95f),
                    (bestRect.top - padH).coerceIn(0f, 0.95f),
                    (bestRect.right + padW).coerceIn(0.05f, 1f),
                    (bestRect.bottom + padH).coerceIn(0.05f, 1f)
                )
            } else {
                null
            }
        } finally {
            if (small !== searchBitmap) small.recycle()
        }
    }

    /**
     * Runs the 4-step pipeline on the auto-detected card bitmap:
     * 1. Cuts upscaled bottom strip (number) & top strip (name), plus computes artwork dHash.
     * 2. Runs OCR on bottom & top strips (with full-card positional fallback if strips miss).
     * 3. Compares artwork dHash + color signature.
     * 4. Scores candidates & returns Top 3.
     */
    suspend fun analyzeCardBitmap(
        cardBitmap: Bitmap,
        catalogCards: List<CardCatalogEntity>,
        visualHashes: List<CardVisualHashEntity>
    ): ScanMatchResult = withContext(Dispatchers.Default) {
        val rawBottom = CardVisualHasher.cropNormalized(cardBitmap, 0.00f, 0.76f, 1.00f, 1.00f)
        val rawTop = CardVisualHasher.cropNormalized(cardBitmap, 0.00f, 0.00f, 1.00f, 0.30f)
        val bottomUpscaled = upscaleIfSmall(rawBottom, minHeight = 260)
        val topUpscaled = upscaleIfSmall(rawTop, minHeight = 260)

        try {
            val hasJpCatalog = catalogCards.any {
                it.language.equals("ja", ignoreCase = true) || it.language.equals("jp", ignoreCase = true)
            }

            // Run dHash fingerprinting + bottom OCR + top Latin OCR + JP OCR in parallel!
            val (fingerprint, bottomInitial, topLatinInitial, topJpText) = coroutineScope {
                val fpDeferred = async { CardVisualHasher.computeFingerprint(cardBitmap) }
                val bottomDeferred = async { runOcrText(latinRecognizer, bottomUpscaled) }
                val topLatinDeferred = async { runOcrText(latinRecognizer, topUpscaled) }
                val topJpDeferred = async {
                    if (hasJpCatalog) runOcrText(jpRecognizer, topUpscaled) else ""
                }
                Quadruple(
                    fpDeferred.await(),
                    bottomDeferred.await(),
                    topLatinDeferred.await(),
                    topJpDeferred.await()
                )
            }

            var bottomText = bottomInitial
            var topLatinText = topLatinInitial

            // Fallback: if EITHER number OR name was missed by the strips, run full-card OCR and split by Y
            val initialNumbers = CardScannerMatcher.extractNumberCandidates(bottomText)
            val initialName = CardScannerMatcher.extractNameCandidate(topLatinText)
            if (initialNumbers.isEmpty() || initialName == null) {
                val (fallbackTop, fallbackBottom) = runFullCardPositionalOcr(latinRecognizer, cardBitmap)
                if (initialNumbers.isEmpty() && fallbackBottom.isNotBlank()) {
                    bottomText = "$bottomText\n$fallbackBottom".trim()
                }
                if (initialName == null && fallbackTop.isNotBlank()) {
                    topLatinText = "$topLatinText\n$fallbackTop".trim()
                }
            }

            val combinedTop = if (topJpText.isNotBlank() && topLatinText.length < 3) {
                topJpText
            } else {
                "$topLatinText\n$topJpText".trim()
            }

            CardScannerMatcher.match(
                rawBottomText = bottomText,
                rawTopText = combinedTop,
                fingerprint = fingerprint,
                catalogCards = catalogCards,
                visualHashes = visualHashes
            )
        } finally {
            if (bottomUpscaled !== rawBottom) bottomUpscaled.recycle()
            if (topUpscaled !== rawTop) topUpscaled.recycle()
            rawBottom.recycle()
            rawTop.recycle()
        }
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    private fun upscaleIfSmall(bitmap: Bitmap, minHeight: Int): Bitmap {
        if (bitmap.height >= minHeight || bitmap.height <= 0) return bitmap
        val scale = (minHeight.toFloat() / bitmap.height).coerceAtMost(2.5f)
        val newW = max(1, (bitmap.width * scale).toInt())
        val newH = max(1, (bitmap.height * scale).toInt())
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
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

    private suspend fun runFullCardPositionalOcr(
        recognizer: TextRecognizer,
        cardBitmap: Bitmap
    ): Pair<String, String> = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(cardBitmap, 0)
        val h = cardBitmap.height.toFloat().coerceAtLeast(1f)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val topLines = mutableListOf<String>()
                val bottomLines = mutableListOf<String>()
                for (block in result.textBlocks) {
                    val box = block.boundingBox
                    val centerYFrac = if (box != null) box.centerY() / h else 0.5f
                    if (centerYFrac <= 0.28f) {
                        topLines.add(block.text)
                    } else if (centerYFrac >= 0.72f) {
                        bottomLines.add(block.text)
                    }
                }
                if (cont.isActive) {
                    cont.resume(topLines.joinToString("\n") to bottomLines.joinToString("\n"))
                }
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume("" to "")
            }
    }
}
