package com.example.scanner

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.domain.model.CardLanguage
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NormalizedCardFrame(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val viewportWidth: Float,
    val viewportHeight: Float
)

class CameraScannerAnalyzer(
    private val processingExecutor: Executor,
    private val onObservedLines: (List<OcrObservedLine>) -> Unit
) : ImageAnalysis.Analyzer {

    private companion object {
        const val CROP_MARGIN_RATIO = 0.025f
        const val MIN_INSIDE_FRAME_RATIO = 0.50f
    }

    private val recognizerLock = Any()
    private val isFrameInFlight = AtomicBoolean(false)
    private val isClosed = AtomicBoolean(false)

    @Volatile
    private var cardFrame: NormalizedCardFrame? = null

    @Volatile
    private var enabledLanguages: Set<CardLanguage> = CardLanguage.entries.toSet()

    @Volatile
    private var latinRecognizer: TextRecognizer? = null

    @Volatile
    private var japaneseRecognizer: TextRecognizer? = null

    @Volatile
    private var chineseRecognizer: TextRecognizer? = null

    private var cjkToggleCounter: Int = 0

    fun updateCardFrame(frame: NormalizedCardFrame) {
        if (frame.right > frame.left && frame.bottom > frame.top) {
            cardFrame = frame
        }
    }

    fun updateEnabledLanguages(languages: Set<CardLanguage>) {
        val sanitized = CardLanguage.entries
            .filter { languages.contains(it) }
            .toSet()
            .ifEmpty { setOf(CardLanguage.ENGLISH) }
        enabledLanguages = sanitized
    }

    override fun analyze(imageProxy: ImageProxy) {
        if (isClosed.get() || !isFrameInFlight.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val rotation = imageProxy.imageInfo.rotationDegrees
        val rawBitmap: Bitmap? = try {
            imageProxy.toBitmap()
        } catch (_: Throwable) {
            null
        } finally {
            imageProxy.close()
        }

        if (rawBitmap == null || isClosed.get()) {
            if (rawBitmap != null && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
            finishFrame(null)
            return
        }

        val prepared = try {
            prepareCroppedCardBitmap(rawBitmap, rotation)
        } catch (_: Throwable) {
            if (!rawBitmap.isRecycled) rawBitmap.recycle()
            null
        }

        if (prepared == null || isClosed.get()) {
            prepared?.bitmap?.let { if (!it.isRecycled) it.recycle() }
            finishFrame(null)
            return
        }

        val activeLanguages = enabledLanguages
        val inputImage = InputImage.fromBitmap(prepared.bitmap, 0)

        // Single-language mode: skip language detection completely and run only that language's recognizer
        val singleLang = activeLanguages.singleOrNull()
        if (singleLang != null) {
            val singleClient = when (singleLang) {
                CardLanguage.ENGLISH -> getLatinRecognizer()
                CardLanguage.JAPANESE -> getJapaneseRecognizer()
                CardLanguage.CHINESE -> getChineseRecognizer()
            }
            if (singleClient == null) {
                finishFrame(prepared.bitmap)
                return
            }
            singleClient.process(inputImage)
                .addOnSuccessListener(processingExecutor) { visionText ->
                    if (!isClosed.get()) {
                        val lines = extractRoiLines(visionText, prepared.cardBoundsInCrop)
                        emitOrderedLines(lines)
                    }
                }
                .addOnCompleteListener(processingExecutor) {
                    finishFrame(prepared.bitmap)
                }
            return
        }

        // Dual CJK mode (JP + ZH without EN): run Japanese first; fall back to Chinese when no Kana/JP-promo is found
        if (CardLanguage.ENGLISH !in activeLanguages) {
            val jpClient = getJapaneseRecognizer()
            if (jpClient == null) {
                finishFrame(prepared.bitmap)
                return
            }
            jpClient.process(inputImage)
                .addOnSuccessListener(processingExecutor) { jpVisionText ->
                    if (isClosed.get()) {
                        finishFrame(prepared.bitmap)
                        return@addOnSuccessListener
                    }
                    val jpLines = extractRoiLines(jpVisionText, prepared.cardBoundsInCrop)
                    val hasExplicitJapaneseMarkers = hasJapaneseKanaOrPromoMarkers(jpLines)
                    val zhClient = if (hasExplicitJapaneseMarkers) null else getChineseRecognizer()
                    if (zhClient == null) {
                        emitOrderedLines(jpLines)
                        finishFrame(prepared.bitmap)
                    } else {
                        zhClient.process(inputImage)
                            .addOnSuccessListener(processingExecutor) { zhVisionText ->
                                if (!isClosed.get()) {
                                    val zhLines = extractRoiLines(zhVisionText, prepared.cardBoundsInCrop)
                                    val merged = mergeCjkLines(primaryLines = zhLines, fallbackLines = jpLines)
                                    emitOrderedLines(merged)
                                }
                            }
                            .addOnFailureListener(processingExecutor) {
                                if (!isClosed.get()) {
                                    emitOrderedLines(jpLines)
                                }
                            }
                            .addOnCompleteListener(processingExecutor) {
                                finishFrame(prepared.bitmap)
                            }
                    }
                }
                .addOnFailureListener(processingExecutor) {
                    finishFrame(prepared.bitmap)
                }
            return
        }

        // Multi-language mode with English enabled (EN+JP, EN+ZH, or EN+JP+ZH)
        val latin = getLatinRecognizer()
        if (latin == null) {
            finishFrame(prepared.bitmap)
            return
        }

        latin.process(inputImage)
            .addOnSuccessListener(processingExecutor) { latinVisionText ->
                if (isClosed.get()) {
                    finishFrame(prepared.bitmap)
                    return@addOnSuccessListener
                }
                val latinLines = extractRoiLines(latinVisionText, prepared.cardBoundsInCrop)
                val cjkTarget = chooseSecondaryCjkTarget(latinLines, activeLanguages)

                if (cjkTarget == CjkPassTarget.NONE) {
                    emitOrderedLines(latinLines)
                    finishFrame(prepared.bitmap)
                } else {
                    val cjkClient = when (cjkTarget) {
                        CjkPassTarget.JAPANESE -> getJapaneseRecognizer()
                        CjkPassTarget.CHINESE -> getChineseRecognizer()
                        CjkPassTarget.NONE -> null
                    }
                    if (cjkClient == null) {
                        emitOrderedLines(latinLines)
                        finishFrame(prepared.bitmap)
                    } else {
                        cjkClient.process(inputImage)
                            .addOnSuccessListener(processingExecutor) { cjkVisionText ->
                                if (!isClosed.get()) {
                                    val cjkLines = extractRoiLines(cjkVisionText, prepared.cardBoundsInCrop)
                                    val merged = mergeMultilingualLines(latinLines, cjkLines)
                                    emitOrderedLines(merged)
                                }
                            }
                            .addOnFailureListener(processingExecutor) {
                                if (!isClosed.get()) {
                                    emitOrderedLines(latinLines)
                                }
                            }
                            .addOnCompleteListener(processingExecutor) {
                                finishFrame(prepared.bitmap)
                            }
                    }
                }
            }
            .addOnFailureListener(processingExecutor) {
                finishFrame(prepared.bitmap)
            }
    }

    fun close() {
        isClosed.set(true)
        if (!isFrameInFlight.get()) {
            closeRecognizersSafe()
        }
    }

    private fun finishFrame(bitmap: Bitmap?) {
        if (bitmap != null && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        isFrameInFlight.set(false)
        if (isClosed.get()) {
            closeRecognizersSafe()
        }
    }

    private fun closeRecognizersSafe() {
        synchronized(recognizerLock) {
            runCatching { latinRecognizer?.close() }
            runCatching { japaneseRecognizer?.close() }
            runCatching { chineseRecognizer?.close() }
            latinRecognizer = null
            japaneseRecognizer = null
            chineseRecognizer = null
        }
    }

    private fun getLatinRecognizer(): TextRecognizer? = synchronized(recognizerLock) {
        if (isClosed.get()) return null
        latinRecognizer ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also {
            latinRecognizer = it
        }
    }

    private fun getJapaneseRecognizer(): TextRecognizer? = synchronized(recognizerLock) {
        if (isClosed.get()) return null
        japaneseRecognizer ?: TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()).also {
            japaneseRecognizer = it
        }
    }

    private fun getChineseRecognizer(): TextRecognizer? = synchronized(recognizerLock) {
        if (isClosed.get()) return null
        chineseRecognizer ?: TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()).also {
            chineseRecognizer = it
        }
    }

    private enum class CjkPassTarget {
        NONE,
        JAPANESE,
        CHINESE
    }

    private fun hasJapaneseKanaOrPromoMarkers(lines: List<OcrObservedLine>): Boolean {
        val numberText = lines
            .filter { it.roiZone == OcrRoiZone.NUMBER_LEFT || it.roiZone == OcrRoiZone.NUMBER_RIGHT }
            .joinToString(" ") { it.text }
        if (Regex("""/(?:SV|S|SM|XY|BW|DPT|DP|L|ADV|PCG|M)-P\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(numberText)
        ) {
            return true
        }
        return lines.any { line ->
            line.roiZone == OcrRoiZone.TITLE && line.text.any { ch ->
                ch in '\u3040'..'\u309F' || ch in '\u30A0'..'\u30FF' || ch in '\uFF65'..'\uFF9F'
            }
        }
    }

    private fun chooseSecondaryCjkTarget(
        latinLines: List<OcrObservedLine>,
        activeLanguages: Set<CardLanguage>
    ): CjkPassTarget {
        val hasJa = CardLanguage.JAPANESE in activeLanguages
        val hasZh = CardLanguage.CHINESE in activeLanguages
        if (!hasJa && !hasZh) return CjkPassTarget.NONE

        val numberText = latinLines
            .filter { it.roiZone == OcrRoiZone.NUMBER_LEFT || it.roiZone == OcrRoiZone.NUMBER_RIGHT }
            .joinToString(" ") { it.text }
        if (hasJa && Regex("""/(?:SV|S|SM|XY|BW|DPT|DP|L|ADV|PCG|M)-P\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(numberText)
        ) {
            return CjkPassTarget.JAPANESE
        }

        val titleLines = latinLines.filter { it.roiZone == OcrRoiZone.TITLE }
        val hasStrongLatinTitle = titleLines.any { line ->
            val letters = line.text.count { it in 'A'..'Z' || it in 'a'..'z' }
            letters >= 3
        }
        if (hasStrongLatinTitle) {
            return CjkPassTarget.NONE
        }

        return when {
            hasJa && hasZh -> {
                val useJapanese = (cjkToggleCounter++ % 2 == 0)
                if (useJapanese) CjkPassTarget.JAPANESE else CjkPassTarget.CHINESE
            }
            hasJa -> CjkPassTarget.JAPANESE
            else -> CjkPassTarget.CHINESE
        }
    }

    private fun mergeCjkLines(
        primaryLines: List<OcrObservedLine>,
        fallbackLines: List<OcrObservedLine>
    ): List<OcrObservedLine> {
        val primaryTitles = primaryLines.filter {
            it.roiZone == OcrRoiZone.TITLE && it.text.any { ch -> CardOcrParser.isCjkOrKanaChar(ch) }
        }
        val mergedTitles = primaryTitles.ifEmpty {
            fallbackLines.filter { it.roiZone == OcrRoiZone.TITLE }
        }
        val numbers = (primaryLines + fallbackLines)
            .filter { it.roiZone == OcrRoiZone.NUMBER_LEFT || it.roiZone == OcrRoiZone.NUMBER_RIGHT }
            .distinctBy { "${it.roiZone}:${it.text}" }
        val otherInside = primaryLines.filter { it.roiZone == OcrRoiZone.OTHER_INSIDE }
        return mergedTitles + numbers + otherInside
    }

    private fun mergeMultilingualLines(
        latinLines: List<OcrObservedLine>,
        cjkLines: List<OcrObservedLine>
    ): List<OcrObservedLine> {
        val cjkTitleLines = cjkLines.filter {
            it.roiZone == OcrRoiZone.TITLE && it.text.any { ch -> CardOcrParser.isCjkOrKanaChar(ch) }
        }
        val mergedTitles = if (cjkTitleLines.isNotEmpty()) {
            cjkTitleLines + latinLines.filter {
                it.roiZone == OcrRoiZone.TITLE &&
                    it.text.count { ch -> ch in 'A'..'Z' || ch in 'a'..'z' } >= 4
            }
        } else {
            latinLines.filter { it.roiZone == OcrRoiZone.TITLE }
        }

        val latinNumberLines = latinLines.filter {
            it.roiZone == OcrRoiZone.NUMBER_LEFT || it.roiZone == OcrRoiZone.NUMBER_RIGHT
        }
        val cjkNumberLines = cjkLines.filter {
            it.roiZone == OcrRoiZone.NUMBER_LEFT || it.roiZone == OcrRoiZone.NUMBER_RIGHT
        }
        val mergedNumbers = (latinNumberLines + cjkNumberLines).distinctBy { "${it.roiZone}:${it.text}" }
        val otherInside = latinLines.filter { it.roiZone == OcrRoiZone.OTHER_INSIDE }

        return (mergedNumbers + mergedTitles + otherInside)
    }

    private fun emitOrderedLines(observedLines: List<OcrObservedLine>) {
        val ordered = observedLines.sortedWith(
            compareBy<OcrObservedLine> { line ->
                when (line.roiZone) {
                    OcrRoiZone.NUMBER_LEFT -> 0
                    OcrRoiZone.NUMBER_RIGHT -> 1
                    OcrRoiZone.TITLE -> 2
                    else -> 3
                }
            }.thenByDescending { it.cy }.thenBy { it.cx }
        )
        onObservedLines(ordered)
    }

    private data class CardBoundsInCrop(
        val leftPx: Float,
        val topPx: Float,
        val widthPx: Float,
        val heightPx: Float
    )

    private data class PreparedCardCrop(
        val bitmap: Bitmap,
        val cardBoundsInCrop: CardBoundsInCrop
    )

    private fun prepareCroppedCardBitmap(rawBitmap: Bitmap, rotation: Int): PreparedCardCrop {
        val uprightW = (if (rotation == 90 || rotation == 270) rawBitmap.height else rawBitmap.width)
            .coerceAtLeast(1)
            .toFloat()
        val uprightH = (if (rotation == 90 || rotation == 270) rawBitmap.width else rawBitmap.height)
            .coerceAtLeast(1)
            .toFloat()

        // Map PreviewView (ScaleType.FILL_CENTER) card reticle to upright camera buffer [0..1]
        val frame = cardFrame
        val (cardL, cardT, cardR, cardB) = if (frame != null && frame.viewportWidth > 0f && frame.viewportHeight > 0f) {
            val scale = max(frame.viewportWidth / uprightW, frame.viewportHeight / uprightH)
            val scaledW = uprightW * scale
            val scaledH = uprightH * scale
            val bL = (0.5f + (frame.left - 0.5f) * (frame.viewportWidth / scaledW)).coerceIn(0f, 1f)
            val bR = (0.5f + (frame.right - 0.5f) * (frame.viewportWidth / scaledW)).coerceIn(0f, 1f)
            val bT = (0.5f + (frame.top - 0.5f) * (frame.viewportHeight / scaledH)).coerceIn(0f, 1f)
            val bB = (0.5f + (frame.bottom - 0.5f) * (frame.viewportHeight / scaledH)).coerceIn(0f, 1f)
            if (bR - bL > 0.1f && bB - bT > 0.1f) {
                floatArrayOf(bL, bT, bR, bB)
            } else {
                floatArrayOf(0.15f, 0.14f, 0.85f, 0.86f)
            }
        } else {
            floatArrayOf(0.15f, 0.14f, 0.85f, 0.86f)
        }

        val cardW = (cardR - cardL).coerceAtLeast(0.1f)
        val cardH = (cardB - cardT).coerceAtLeast(0.1f)
        val cropL = (cardL - cardW * CROP_MARGIN_RATIO).coerceIn(0f, 1f)
        val cropT = (cardT - cardH * CROP_MARGIN_RATIO).coerceIn(0f, 1f)
        val cropR = (cardR + cardW * CROP_MARGIN_RATIO).coerceIn(0f, 1f)
        val cropB = (cardB + cardH * CROP_MARGIN_RATIO).coerceIn(0f, 1f)

        // Transform upright normalized crop rect into raw sensor normalized rect before rotation
        val (sL, sT, sR, sB) = when (rotation) {
            90 -> floatArrayOf(cropT, 1f - cropR, cropB, 1f - cropL)
            180 -> floatArrayOf(1f - cropR, 1f - cropB, 1f - cropL, 1f - cropT)
            270 -> floatArrayOf(1f - cropB, cropL, 1f - cropT, cropR)
            else -> floatArrayOf(cropL, cropT, cropR, cropB)
        }

        val rawW = rawBitmap.width
        val rawH = rawBitmap.height
        val pxLeft = (sL * rawW).roundToInt().coerceIn(0, (rawW - 1).coerceAtLeast(0))
        val pxTop = (sT * rawH).roundToInt().coerceIn(0, (rawH - 1).coerceAtLeast(0))
        val pxRight = (sR * rawW).roundToInt().coerceIn((pxLeft + 16).coerceAtMost(rawW), rawW)
        val pxBottom = (sB * rawH).roundToInt().coerceIn((pxTop + 16).coerceAtMost(rawH), rawH)
        val pxW = (pxRight - pxLeft).coerceAtLeast(1)
        val pxH = (pxBottom - pxTop).coerceAtLeast(1)

        val sensorCropped = Bitmap.createBitmap(rawBitmap, pxLeft, pxTop, pxW, pxH)
        if (sensorCropped !== rawBitmap && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }

        val uprightCropBitmap = if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(
                sensorCropped,
                0,
                0,
                sensorCropped.width,
                sensorCropped.height,
                matrix,
                true
            )
            if (rotated !== sensorCropped && !sensorCropped.isRecycled) {
                sensorCropped.recycle()
            }
            rotated
        } else {
            sensorCropped
        }

        val cropBitmapW = uprightCropBitmap.width.toFloat().coerceAtLeast(1f)
        val cropBitmapH = uprightCropBitmap.height.toFloat().coerceAtLeast(1f)
        val cropNormW = (cropR - cropL).coerceAtLeast(0.01f)
        val cropNormH = (cropB - cropT).coerceAtLeast(0.01f)

        val bounds = CardBoundsInCrop(
            leftPx = ((cardL - cropL) / cropNormW) * cropBitmapW,
            topPx = ((cardT - cropT) / cropNormH) * cropBitmapH,
            widthPx = ((cardW / cropNormW) * cropBitmapW).coerceAtLeast(1f),
            heightPx = ((cardH / cropNormH) * cropBitmapH).coerceAtLeast(1f)
        )
        return PreparedCardCrop(uprightCropBitmap, bounds)
    }

    private fun extractRoiLines(
        visionText: Text,
        cardBounds: CardBoundsInCrop
    ): List<OcrObservedLine> {
        val result = ArrayList<OcrObservedLine>()
        for (block in visionText.textBlocks) {
            val blockBox = block.boundingBox
            if (blockBox != null) {
                val blockMetrics = measureBoxInCardFrame(blockBox, cardBounds)
                if (blockMetrics.cx !in 0f..1f ||
                    blockMetrics.cy !in 0f..1f ||
                    blockMetrics.insideRatio <= MIN_INSIDE_FRAME_RATIO
                ) {
                    continue
                }
            }

            for (line in block.lines) {
                val rawText = line.text.trim()
                if (rawText.isEmpty()) continue
                val box = line.boundingBox
                if (box == null) {
                    continue
                }

                var metrics = measureBoxInCardFrame(box, cardBounds)
                if (metrics.cx !in 0f..1f ||
                    metrics.cy !in 0f..1f ||
                    metrics.insideRatio <= MIN_INSIDE_FRAME_RATIO
                ) {
                    continue
                }

                var effectiveText = rawText
                // If ML Kit merged a card name on the left with "330 HP" on the right in the Title Y-band,
                // keep only elements whose centers lie inside the Title X-range (<= 0.75).
                if (metrics.cy in CardOcrParser.TITLE_Y_MIN..CardOcrParser.TITLE_Y_MAX &&
                    metrics.left < CardOcrParser.TITLE_X_MAX &&
                    metrics.right > 0.78f &&
                    line.elements.size > 1
                ) {
                    val leftElements = line.elements.filter { el ->
                        val elBox = el.boundingBox ?: return@filter false
                        val elCx = (elBox.centerX() - cardBounds.leftPx) / cardBounds.widthPx
                        elCx in CardOcrParser.TITLE_X_MIN..0.75f
                    }
                    if (leftElements.isNotEmpty()) {
                        val unionRect = Rect(leftElements.first().boundingBox!!)
                        leftElements.drop(1).forEach { el ->
                            el.boundingBox?.let { unionRect.union(it) }
                        }
                        effectiveText = leftElements.joinToString(" ") { it.text.trim() }.trim()
                        metrics = measureBoxInCardFrame(unionRect, cardBounds)
                    } else {
                        continue
                    }
                }

                val zone = CardOcrParser.classifyRoiZone(
                    cx = metrics.cx,
                    cy = metrics.cy,
                    insideFrameFraction = metrics.insideRatio
                )
                if (zone == OcrRoiZone.OUTSIDE) continue

                result.add(
                    OcrObservedLine(
                        text = effectiveText,
                        cx = metrics.cx,
                        cy = metrics.cy,
                        left = metrics.left,
                        top = metrics.top,
                        right = metrics.right,
                        bottom = metrics.bottom,
                        hasSpatialInfo = true,
                        insideFrameFraction = metrics.insideRatio,
                        roiZone = zone
                    )
                )
            }
        }
        return result
    }

    private data class CardBoxMetrics(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val cx: Float,
        val cy: Float,
        val insideRatio: Float
    )

    private fun measureBoxInCardFrame(
        box: Rect,
        cardBounds: CardBoundsInCrop
    ): CardBoxMetrics {
        val normLeft = (box.left - cardBounds.leftPx) / cardBounds.widthPx
        val normRight = (box.right - cardBounds.leftPx) / cardBounds.widthPx
        val normTop = (box.top - cardBounds.topPx) / cardBounds.heightPx
        val normBottom = (box.bottom - cardBounds.topPx) / cardBounds.heightPx
        val cx = (normLeft + normRight) * 0.5f
        val cy = (normTop + normBottom) * 0.5f

        val interW = (min(normRight, 1f) - max(normLeft, 0f)).coerceAtLeast(0f)
        val interH = (min(normBottom, 1f) - max(normTop, 0f)).coerceAtLeast(0f)
        val totalW = (normRight - normLeft).coerceAtLeast(0.0001f)
        val totalH = (normBottom - normTop).coerceAtLeast(0.0001f)
        val insideRatio = ((interW * interH) / (totalW * totalH)).coerceIn(0f, 1f)

        return CardBoxMetrics(
            left = normLeft,
            top = normTop,
            right = normRight,
            bottom = normBottom,
            cx = cx,
            cy = cy,
            insideRatio = insideRatio
        )
    }
}
