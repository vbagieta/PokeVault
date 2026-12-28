package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.fastCoerceIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Shared damped-spring drag controller adapted from Kyant0/AndroidLiquidGlass.
 * Drives the liquid squash-and-stretch morphing of both LiquidToggle and LiquidBottomTabs.
 */
internal class LiquidDampedDragAnimation(
    private val animationScope: CoroutineScope,
    initialValue: Float,
    private val valueRange: ClosedRange<Float>,
    visibilityThreshold: Float,
    private val initialScale: Float,
    private val pressedScale: Float,
    private val onDragStarted: LiquidDampedDragAnimation.(position: Offset) -> Unit,
    private val onDragStopped: LiquidDampedDragAnimation.() -> Unit,
    private val onDrag: LiquidDampedDragAnimation.(size: IntSize, dragAmount: Offset) -> Unit,
) {
    private val valueAnimationSpec = spring(1f, 1000f, visibilityThreshold)
    private val velocityAnimationSpec = spring(0.5f, 300f, visibilityThreshold * 10f)
    private val velocityResetAnimationSpec = spring(0.75f, 520f, visibilityThreshold * 10f)
    private val pressProgressAnimationSpec = spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec = spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec = spring(0.7f, 250f, 0.001f)

    private val valueAnimation = Animatable(initialValue, visibilityThreshold)
    private val velocityAnimation = Animatable(0f, 5f)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(initialScale, 0.001f)
    private val scaleYAnimation = Animatable(initialScale, 0.001f)

    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()
    private var velocityDecayJob: Job? = null

    var lastPointerPosition: Offset = Offset.Zero
        private set

    val value: Float get() = valueAnimation.value
    val targetValue: Float get() = valueAnimation.targetValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            lastPointerPosition = down.position
            onDragStarted(down.position)
            press()
            var lastPosition = down.position
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) {
                        break
                    }
                    lastPointerPosition = change.position
                    val dragAmount = change.position - lastPosition
                    lastPosition = change.position
                    change.consume()
                    if (dragAmount != Offset.Zero) {
                        onDrag(size, dragAmount)
                    }
                }
            } finally {
                onDragStopped()
                release()
            }
        }
    }

    fun press() {
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    fun release() {
        animationScope.launch {
            withFrameNanos { }
            if (value != targetValue) {
                val threshold = (valueRange.endInclusive - valueRange.start) * 0.08f
                kotlinx.coroutines.withTimeoutOrNull(140L) {
                    snapshotFlow { valueAnimation.value }
                        .filter { abs(it - valueAnimation.targetValue) < threshold }
                        .first()
                }
            }
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
        }
    }

    fun snapValue(newValue: Float) {
        val target = newValue.coerceIn(valueRange)
        animationScope.launch {
            mutatorMutex.mutate {
                valueAnimation.snapTo(target)
            }
        }
    }

    /**
     * Immediate 1:1 drag update without spring lag or competing coroutines.
     */
    fun dragToValue(newValue: Float) {
        val target = newValue.coerceIn(valueRange)
        animationScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            mutatorMutex.mutate {
                valueAnimation.snapTo(target)
                updateVelocityFor(target)
            }
        }
    }

    fun updateValue(newValue: Float) {
        val target = newValue.coerceIn(valueRange)
        animationScope.launch {
            valueAnimation.animateTo(target, valueAnimationSpec) { updateVelocity() }
        }
    }

    fun animateToValue(newValue: Float) {
        velocityDecayJob?.cancel()
        velocityDecayJob = null
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val target = newValue.coerceIn(valueRange)
                valueAnimation.animateTo(target, valueAnimationSpec) { updateVelocity() }
                velocityAnimation.animateTo(0f, velocityResetAnimationSpec)
                release()
            }
        }
    }

    fun settleToValue(newValue: Float) {
        velocityDecayJob?.cancel()
        velocityDecayJob = null
        val target = newValue.coerceIn(valueRange)
        animationScope.launch {
            mutatorMutex.mutate {
                launch { valueAnimation.animateTo(target, valueAnimationSpec) }
                launch { velocityAnimation.animateTo(0f, velocityResetAnimationSpec) }
            }
        }
    }

    private fun updateVelocity() {
        velocityTracker.addPosition(
            SystemClock.uptimeMillis(),
            Offset(value, 0f)
        )
        val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
        val targetVelocity = velocityTracker.calculateVelocity().x / span
        animationScope.launch { velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec) }
    }

    private fun updateVelocityFor(currentValue: Float) {
        velocityTracker.addPosition(
            SystemClock.uptimeMillis(),
            Offset(currentValue, 0f)
        )
        val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
        val targetVelocity = velocityTracker.calculateVelocity().x / span
        velocityDecayJob?.cancel()
        animationScope.launch { velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec) }
        velocityDecayJob = animationScope.launch {
            // Allow full bouncy stretch while moving; if finger stops for 85ms (e.g. held at edge), reset cleanly.
            delay(85L)
            velocityAnimation.animateTo(0f, velocityResetAnimationSpec)
        }
    }
}

/**
 * Radial touch illumination adapted from Kyant0/AndroidLiquidGlass InteractiveHighlight.
 * Uses an AGSL RuntimeShader on Android 13+ with smooth translucent fallback on older devices.
 */
internal class LiquidInteractiveHighlight(
    val animationScope: CoroutineScope,
    val position: (size: Size, offset: Offset) -> Offset = { _, offset -> offset }
) {
    private val pressProgressAnimationSpec = spring(0.5f, 300f, 0.001f)
    private val positionAnimationSpec = spring(0.5f, 300f, Offset.VisibilityThreshold)

    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val positionAnimation =
        Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private var startPosition = Offset.Zero

    private val shader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        RuntimeShader(
            """
            uniform float2 size;
            layout(color) uniform half4 color;
            uniform float radius;
            uniform float2 position;

            half4 main(float2 coord) {
                float dist = distance(coord, position);
                float intensity = smoothstep(radius, radius * 0.5, dist);
                return color * intensity;
            }
            """.trimIndent()
        )
    } else {
        null
    }

    val modifier: Modifier = Modifier.drawWithContent {
        val progress = pressProgressAnimation.value
        if (progress > 0f) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
                drawRect(
                    Color.White.copy(alpha = 0.08f * progress),
                    blendMode = BlendMode.Plus
                )
                val pos = position(size, positionAnimation.value)
                shader.setFloatUniform("size", size.width, size.height)
                shader.setColorUniform("color", Color.White.copy(alpha = 0.16f * progress).toArgb())
                shader.setFloatUniform("radius", size.minDimension * 1.5f)
                shader.setFloatUniform(
                    "position",
                    pos.x.fastCoerceIn(0f, size.width),
                    pos.y.fastCoerceIn(0f, size.height)
                )
                drawRect(
                    ShaderBrush(shader),
                    blendMode = BlendMode.Plus
                )
            } else {
                drawRect(
                    Color.White.copy(alpha = 0.22f * progress),
                    blendMode = BlendMode.Plus
                )
            }
        }
        drawContent()
    }

    val gestureModifier: Modifier = Modifier.pointerInput(animationScope) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            startPosition = down.position
            animationScope.launch {
                launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
                launch { positionAnimation.snapTo(startPosition) }
            }
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) break
                    animationScope.launch { positionAnimation.snapTo(change.position) }
                }
            } finally {
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                    launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
                }
            }
        }
    }
}
