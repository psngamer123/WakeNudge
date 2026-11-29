package com.riyadm.wakenudge.missions.breathe

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.missions.ui.MissionProgress
import com.riyadm.wakenudge.missions.ui.MissionPrompt
import com.riyadm.wakenudge.missions.ui.MissionScaffold
import com.riyadm.wakenudge.ui.components.rememberReduceMotion
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlinx.coroutines.delay

private enum class BreathPhase { READY, INHALE, HOLD, EXHALE, DONE }

/**
 * Mindful guided breathing mission ("Respiración guiada"): guides the user through energizing
 * Inhale -> Hold -> Exhale cycles. Each cycle requires an explicit tap to start so a half-asleep
 * user cannot sleep through an unattended timer.
 */
@Composable
internal fun BreatheMission(
    config: MissionConfig,
    onInteraction: () -> Unit,
    onComplete: () -> Unit,
) {
    val haptics = LocalWakeHaptics.current
    val reduceMotion = rememberReduceMotion()
    val totalCycles = config.count.coerceIn(1, 10)
    val latestComplete by rememberUpdatedState(onComplete)

    val (inhaleSec, holdSec, exhaleSec) = remember(config.difficulty) {
        when (config.difficulty) {
            Difficulty.EASY -> Triple(3, 2, 3)
            Difficulty.MEDIUM -> Triple(4, 3, 4)
            Difficulty.HARD -> Triple(4, 4, 4)
        }
    }

    var completedCycles by rememberSaveable { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(BreathPhase.READY) }
    var secondsLeft by remember { mutableIntStateOf(inhaleSec) }
    var cycleRunId by remember { mutableIntStateOf(0) }

    LaunchedEffect(cycleRunId) {
        if (cycleRunId == 0 || completedCycles >= totalCycles) return@LaunchedEffect
        phase = BreathPhase.INHALE
        haptics.tick()
        for (s in inhaleSec downTo 1) {
            secondsLeft = s
            delay(1_000)
        }
        phase = BreathPhase.HOLD
        haptics.tick()
        for (s in holdSec downTo 1) {
            secondsLeft = s
            delay(1_000)
        }
        phase = BreathPhase.EXHALE
        haptics.tick()
        for (s in exhaleSec downTo 1) {
            secondsLeft = s
            delay(1_000)
        }
        completedCycles++
        haptics.confirm()
        if (completedCycles >= totalCycles) {
            phase = BreathPhase.DONE
            delay(450)
            latestComplete()
        } else {
            phase = BreathPhase.READY
        }
    }

    val scheme = MaterialTheme.colorScheme
    val targetOrbColor = when (phase) {
        BreathPhase.READY -> scheme.secondaryContainer
        BreathPhase.INHALE -> scheme.primary
        BreathPhase.HOLD -> scheme.tertiary
        BreathPhase.EXHALE -> scheme.secondary
        BreathPhase.DONE -> scheme.primary
    }
    val orbColor by animateColorAsState(targetOrbColor, WakeMotion.defaultEffects(), label = "breathColor")

    val targetScale = when (phase) {
        BreathPhase.READY -> 0.58f
        BreathPhase.INHALE -> 0.96f
        BreathPhase.HOLD -> 1.0f
        BreathPhase.EXHALE -> 0.56f
        BreathPhase.DONE -> 0.85f
    }
    val animDuration = when (phase) {
        BreathPhase.INHALE -> inhaleSec * 1_000
        BreathPhase.EXHALE -> exhaleSec * 1_000
        else -> 450
    }
    val orbScale by animateFloatAsState(
        targetValue = if (reduceMotion) 0.78f else targetScale,
        animationSpec = tween(durationMillis = animDuration, easing = FastOutSlowInEasing),
        label = "breathScale",
    )

    val phaseTitle = when (phase) {
        BreathPhase.READY -> stringResource(R.string.mission_breathe_tap_start)
        BreathPhase.INHALE -> stringResource(R.string.mission_breathe_inhale)
        BreathPhase.HOLD -> stringResource(R.string.mission_breathe_hold)
        BreathPhase.EXHALE -> stringResource(R.string.mission_breathe_exhale)
        BreathPhase.DONE -> stringResource(R.string.mission_focus_done)
    }

    val phaseHint = when (phase) {
        BreathPhase.READY -> stringResource(R.string.mission_breathe_ready_hint)
        BreathPhase.DONE -> stringResource(R.string.mission_all_done)
        else -> stringResource(R.string.mission_breathe_countdown, secondsLeft)
    }

    MissionScaffold(scrollable = false, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionProgress(
            progress = completedCycles.toFloat() / totalCycles,
            label = stringResource(R.string.mission_breathe_progress, minOf(completedCycles + 1, totalCycles), totalCycles),
        )
        MissionPrompt(
            title = phaseTitle,
            body = phaseHint,
        )
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val tapDesc = stringResource(R.string.mission_breathe_tap_start)
            Box(
                modifier = Modifier
                    .size(260.dp)
                    .clip(CircleShape)
                    .testTag("breathe_orb")
                    .clickable(
                        enabled = phase == BreathPhase.READY,
                        role = Role.Button,
                        onClickLabel = tapDesc,
                        onClick = {
                            onInteraction()
                            haptics.click()
                            cycleRunId++
                        },
                    )
                    .semantics { contentDescription = "$phaseTitle. $phaseHint" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.minDimension / 2f
                    val activeRadius = maxRadius * orbScale
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                orbColor.copy(alpha = 0.42f),
                                orbColor.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = maxRadius,
                        ),
                        radius = maxRadius,
                        center = center,
                    )
                    drawCircle(
                        color = orbColor.copy(alpha = 0.25f),
                        radius = (activeRadius * 1.12f).coerceAtMost(maxRadius),
                        center = center,
                    )
                    drawCircle(
                        color = orbColor,
                        radius = activeRadius * 0.72f,
                        center = center,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (phase == BreathPhase.DONE) Icons.Filled.Check else Icons.Filled.Air,
                        contentDescription = null,
                        tint = if (phase == BreathPhase.READY) scheme.onSecondaryContainer else scheme.onPrimary,
                        modifier = Modifier.size(36.dp),
                    )
                    if (phase == BreathPhase.INHALE || phase == BreathPhase.HOLD || phase == BreathPhase.EXHALE) {
                        Text(
                            text = "${secondsLeft}s",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}
