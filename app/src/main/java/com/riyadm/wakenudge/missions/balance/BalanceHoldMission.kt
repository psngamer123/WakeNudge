package com.riyadm.wakenudge.missions.balance

import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.missions.ui.MissionProgress
import com.riyadm.wakenudge.missions.ui.MissionPrompt
import com.riyadm.wakenudge.missions.ui.MissionScaffold
import com.riyadm.wakenudge.missions.ui.SensorEventsEffect
import com.riyadm.wakenudge.missions.ui.hasSensor
import com.riyadm.wakenudge.missions.ui.rememberScreenReaderOn
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

/** Pure JVM-testable bubble-level balance mission controller. */
class BalanceHoldLogic(
    val difficulty: Difficulty,
    private val random: Random = Random.Default,
) {
    var targetX: Float = 0f
        private set
    var targetY: Float = 0f
        private set
    var bubbleX: Float = 0f
        private set
    var bubbleY: Float = 0f
        private set
    var holdProgress: Float = 0f
        private set

    val targetRadius: Float = when (difficulty) {
        Difficulty.EASY -> 0.36f
        Difficulty.MEDIUM -> 0.27f
        Difficulty.HARD -> 0.20f
    }

    val holdDurationMs: Long = when (difficulty) {
        Difficulty.EASY -> 1_600L
        Difficulty.MEDIUM -> 2_100L
        Difficulty.HARD -> 2_600L
    }

    init {
        nextTarget()
    }

    fun nextTarget() {
        val angle = random.nextDouble(0.0, Math.PI * 2.0)
        val radius = when (difficulty) {
            Difficulty.EASY -> 0.35 + random.nextDouble() * 0.20
            Difficulty.MEDIUM -> 0.42 + random.nextDouble() * 0.24
            Difficulty.HARD -> 0.48 + random.nextDouble() * 0.24
        }
        targetX = (cos(angle) * radius).toFloat().coerceIn(-0.74f, 0.74f)
        targetY = (sin(angle) * radius).toFloat().coerceIn(-0.74f, 0.74f)
        holdProgress = 0f
    }

    /** Updates bubble coordinates from accelerometer tilt (m/s^2) with gentle low-pass smoothing. */
    fun updateFromTilt(ax: Float, ay: Float) {
        val rawX = (-ax / 5.5f).coerceIn(-1f, 1f)
        val rawY = (ay / 5.5f).coerceIn(-1f, 1f)
        bubbleX += (rawX - bubbleX) * 0.24f
        bubbleY += (rawY - bubbleY) * 0.24f
    }

    /** Direct bubble positioning for touch/accessibility fallback on devices without accelerometers. */
    fun updateFromPointer(nx: Float, ny: Float) {
        bubbleX = nx.coerceIn(-1f, 1f)
        bubbleY = ny.coerceIn(-1f, 1f)
    }

    fun isInsideTarget(): Boolean = hypot((bubbleX - targetX).toDouble(), (bubbleY - targetY).toDouble()) <= targetRadius

    /** Advances hold timer by [deltaMs]. Returns true the moment the round completes. */
    fun step(deltaMs: Long): Boolean {
        if (deltaMs <= 0L) return false
        val stepFrac = deltaMs.toFloat() / holdDurationMs.toFloat()
        holdProgress = if (isInsideTarget()) {
            (holdProgress + stepFrac).coerceAtMost(1f)
        } else {
            (holdProgress - stepFrac * 0.55f).coerceAtLeast(0f)
        }
        return holdProgress >= 1f
    }
}

@Composable
internal fun BalanceHoldMission(config: MissionConfig, onInteraction: () -> Unit, onComplete: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalWakeHaptics.current
    val screenReader = rememberScreenReaderOn()
    val hasAccel = remember(context) { context.hasSensor(Sensor.TYPE_ACCELEROMETER) }
    val useTouchMode = !hasAccel || screenReader
    val total = config.count.coerceAtLeast(1)
    var solved by rememberSaveable { mutableIntStateOf(0) }
    var finished by rememberSaveable { mutableStateOf(false) }
    val logic = remember(config.difficulty) { BalanceHoldLogic(config.difficulty) }

    var bx by remember { mutableFloatStateOf(0f) }
    var by by remember { mutableFloatStateOf(0f) }
    var tx by remember { mutableFloatStateOf(logic.targetX) }
    var ty by remember { mutableFloatStateOf(logic.targetY) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var inTarget by remember { mutableStateOf(false) }

    if (!useTouchMode) {
        SensorEventsEffect(Sensor.TYPE_ACCELEROMETER, enabled = !finished, samplingPeriodUs = SensorManager.SENSOR_DELAY_GAME) { event ->
            logic.updateFromTilt(event.values[0], event.values[1])
            bx = logic.bubbleX
            by = logic.bubbleY
        }
    }

    LaunchedEffect(finished) {
        if (finished) {
            delay(420)
            onComplete()
            return@LaunchedEffect
        }
        var lastTick = System.currentTimeMillis()
        var lastInteract = 0L
        while (!finished) {
            delay(33)
            val now = System.currentTimeMillis()
            val dt = (now - lastTick).coerceIn(1L, 120L)
            lastTick = now
            val wasIn = inTarget
            val completedRound = logic.step(dt)
            inTarget = logic.isInsideTarget()
            holdProgress = logic.holdProgress
            if (inTarget && !wasIn) haptics.tick()
            if (inTarget && now - lastInteract > 900L) {
                lastInteract = now
                onInteraction()
            }
            if (completedRound) {
                val next = solved + 1
                solved = next
                if (next >= total) {
                    haptics.confirm()
                    finished = true
                } else {
                    haptics.threshold()
                    logic.nextTarget()
                    tx = logic.targetX
                    ty = logic.targetY
                    holdProgress = 0f
                }
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    val ringColor by animateColorAsState(
        if (inTarget) scheme.tertiary else scheme.primary,
        WakeMotion.fastEffects(),
        label = "balanceRingColor",
    )

    MissionScaffold(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionProgress(
            progress = solved.toFloat() / total,
            label = stringResource(R.string.mission_balance_progress, minOf(solved + 1, total), total),
        )
        MissionPrompt(
            title = stringResource(R.string.mission_balance_prompt),
            body = stringResource(if (useTouchMode) R.string.mission_balance_hint_touch else R.string.mission_balance_hint_tilt),
        )
        Surface(
            shape = RoundedCornerShape(36.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(maxWidth = 320.dp, maxHeight = 320.dp)
                .aspectRatio(1f)
                .testTag("balance_arena"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(useTouchMode, finished) {
                        if (!useTouchMode || finished) return@pointerInput
                        detectDragGestures { change, _ ->
                            change.consume()
                            val halfW = size.width / 2f
                            val halfH = size.height / 2f
                            if (halfW > 0f && halfH > 0f) {
                                val nx = ((change.position.x - halfW) / (halfW * 0.8f)).coerceIn(-1f, 1f)
                                val ny = ((change.position.y - halfH) / (halfH * 0.8f)).coerceIn(-1f, 1f)
                                logic.updateFromPointer(nx, ny)
                                bx = logic.bubbleX
                                by = logic.bubbleY
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize().padding(18.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val arenaRadius = minOf(cx, cy) * 0.92f

                    // Outer guide rings and crosshair
                    drawCircle(
                        color = scheme.outlineVariant.copy(alpha = 0.45f),
                        radius = arenaRadius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        color = scheme.outlineVariant.copy(alpha = 0.25f),
                        radius = arenaRadius * 0.5f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawLine(
                        color = scheme.outlineVariant.copy(alpha = 0.22f),
                        start = Offset(cx - arenaRadius, cy),
                        end = Offset(cx + arenaRadius, cy),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = scheme.outlineVariant.copy(alpha = 0.22f),
                        start = Offset(cx, cy - arenaRadius),
                        end = Offset(cx, cy + arenaRadius),
                        strokeWidth = 1.dp.toPx(),
                    )

                    // Target zone + progress arc
                    val targetCenter = Offset(cx + tx * arenaRadius * 0.78f, cy + ty * arenaRadius * 0.78f)
                    val targetPx = logic.targetRadius * arenaRadius * 0.78f
                    drawCircle(
                        color = ringColor.copy(alpha = if (inTarget) 0.22f else 0.12f),
                        radius = targetPx,
                        center = targetCenter,
                    )
                    drawCircle(
                        color = ringColor.copy(alpha = 0.55f),
                        radius = targetPx,
                        center = targetCenter,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    if (holdProgress > 0.01f) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * holdProgress,
                            useCenter = false,
                            topLeft = Offset(targetCenter.x - targetPx, targetCenter.y - targetPx),
                            size = androidx.compose.ui.geometry.Size(targetPx * 2f, targetPx * 2f),
                            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    // Live bubble
                    val bubbleCenter = Offset(cx + bx * arenaRadius * 0.78f, cy + by * arenaRadius * 0.78f)
                    val bubbleRadius = 20.dp.toPx()
                    drawCircle(
                        color = ringColor.copy(alpha = 0.28f),
                        radius = bubbleRadius * 1.45f,
                        center = bubbleCenter,
                    )
                    drawCircle(
                        color = ringColor,
                        radius = bubbleRadius,
                        center = bubbleCenter,
                    )
                    drawCircle(
                        color = scheme.surface.copy(alpha = 0.65f),
                        radius = bubbleRadius * 0.32f,
                        center = Offset(bubbleCenter.x - bubbleRadius * 0.25f, bubbleCenter.y - bubbleRadius * 0.25f),
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (inTarget) scheme.tertiaryContainer else scheme.surfaceContainer,
        ) {
            Text(
                text = stringResource(
                    if (inTarget) R.string.mission_balance_steady else R.string.mission_balance_move,
                    (holdProgress * 100).toInt(),
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (inTarget) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
