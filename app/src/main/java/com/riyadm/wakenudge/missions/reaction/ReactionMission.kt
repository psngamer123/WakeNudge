package com.riyadm.wakenudge.missions.reaction

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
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
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.missions.ui.MissionProgress
import com.riyadm.wakenudge.missions.ui.MissionPrompt
import com.riyadm.wakenudge.missions.ui.MissionScaffold
import com.riyadm.wakenudge.missions.ui.errorShake
import com.riyadm.wakenudge.missions.ui.rememberErrorFeedback
import com.riyadm.wakenudge.ui.components.rememberReduceMotion
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlinx.coroutines.delay

/**
 * Fast cognitive Reflex Tap mission ("Reflejos rápidos"): waits a randomized interval on amber,
 * then flashes emerald GO! Measuring real millisecond latency prevents mindless mashing.
 */
@Composable
internal fun ReactionMission(
    config: MissionConfig,
    onInteraction: () -> Unit,
    onComplete: () -> Unit,
) {
    val haptics = LocalWakeHaptics.current
    val reduceMotion = rememberReduceMotion()
    val feedback = rememberErrorFeedback()
    val targetHits = config.count.coerceIn(1, 15)
    val latestComplete by rememberUpdatedState(onComplete)

    val game = remember(targetHits, config.difficulty) { ReactionGame(targetHits, config.difficulty) }
    var phase by remember(game) { mutableStateOf(game.phase) }
    var hits by remember(game) { mutableIntStateOf(game.hits) }
    var lastMs by remember(game) { mutableStateOf<Long?>(null) }
    var bestMs by remember(game) { mutableStateOf<Long?>(null) }
    var roundNonce by remember(game) { mutableIntStateOf(0) }

    LaunchedEffect(game, roundNonce) {
        if (game.finished) return@LaunchedEffect
        if (phase == ReactionPhase.TOO_EARLY || phase == ReactionPhase.TOO_SLOW) {
            delay(950)
        }
        game.beginWait()
        phase = game.phase
        delay(game.nextWaitDelayMs())
        if (game.phase == ReactionPhase.WAIT) {
            game.triggerGo(SystemClock.elapsedRealtime())
            phase = game.phase
            haptics.tick()
        }
    }

    LaunchedEffect(phase) {
        if (phase == ReactionPhase.DONE) {
            delay(450)
            latestComplete()
        }
    }

    val scheme = MaterialTheme.colorScheme
    val goColor = Color(0xFF16A34A)
    val waitColor = Color(0xFFD97706)
    val targetColor = when (phase) {
        ReactionPhase.WAIT -> waitColor
        ReactionPhase.GO -> goColor
        ReactionPhase.TOO_EARLY, ReactionPhase.TOO_SLOW -> scheme.error
        ReactionPhase.DONE -> scheme.primary
    }
    val padColor by animateColorAsState(targetColor, WakeMotion.fastEffects(), label = "reactionColor")
    val padScale by animateFloatAsState(
        targetValue = if (phase == ReactionPhase.GO && !reduceMotion) 1.07f else 1f,
        animationSpec = WakeMotion.fastSpatial(),
        label = "reactionScale",
    )

    val promptTitle = when (phase) {
        ReactionPhase.WAIT -> stringResource(R.string.mission_reaction_wait)
        ReactionPhase.GO -> stringResource(R.string.mission_reaction_go)
        ReactionPhase.TOO_EARLY -> stringResource(R.string.mission_reaction_too_early)
        ReactionPhase.TOO_SLOW -> stringResource(R.string.mission_reaction_too_slow, lastMs ?: 0L)
        ReactionPhase.DONE -> stringResource(R.string.mission_focus_done)
    }

    val promptBody = when (phase) {
        ReactionPhase.WAIT -> stringResource(R.string.mission_reaction_wait_hint, game.maxReactionMs)
        ReactionPhase.GO -> stringResource(R.string.mission_reaction_go_hint)
        ReactionPhase.TOO_EARLY -> stringResource(R.string.mission_reaction_retry_hint)
        ReactionPhase.TOO_SLOW -> stringResource(R.string.mission_reaction_retry_hint)
        ReactionPhase.DONE -> stringResource(R.string.mission_all_done)
    }

    MissionScaffold(scrollable = false, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionProgress(
            progress = hits.toFloat() / targetHits,
            label = stringResource(R.string.mission_reaction_progress, hits, targetHits),
        )
        MissionPrompt(title = promptTitle, body = promptBody)

        if (lastMs != null || bestMs != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                lastMs?.let { ms ->
                    Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainerHigh) {
                        Text(
                            text = stringResource(R.string.mission_reaction_last_ms, ms),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                bestMs?.let { ms ->
                    Surface(shape = RoundedCornerShape(16.dp), color = scheme.primaryContainer) {
                        Text(
                            text = stringResource(R.string.mission_reaction_best_ms, ms),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(250.dp)
                    .scale(padScale)
                    .errorShake(feedback)
                    .clip(CircleShape)
                    .testTag("reaction_pad")
                    .clickable(
                        enabled = phase == ReactionPhase.WAIT || phase == ReactionPhase.GO,
                        role = Role.Button,
                        onClickLabel = promptTitle,
                        onClick = {
                            onInteraction()
                            when (val res = game.tap(SystemClock.elapsedRealtime())) {
                                ReactionTapOutcome.FalseStart -> {
                                    haptics.reject()
                                    feedback.trigger()
                                    phase = game.phase
                                    roundNonce++
                                }
                                is ReactionTapOutcome.TooSlow -> {
                                    haptics.reject()
                                    feedback.trigger()
                                    lastMs = res.reactionMs
                                    phase = game.phase
                                    roundNonce++
                                }
                                is ReactionTapOutcome.Hit -> {
                                    haptics.confirm()
                                    lastMs = res.reactionMs
                                    bestMs = game.bestMs
                                    hits = game.hits
                                    phase = game.phase
                                    if (!res.finished) roundNonce++
                                }
                                ReactionTapOutcome.Ignored -> Unit
                            }
                        },
                    )
                    .semantics { contentDescription = "$promptTitle. $promptBody" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(padColor.copy(alpha = 0.45f), Color.Transparent),
                            center = center,
                            radius = maxRadius,
                        ),
                        radius = maxRadius,
                        center = center,
                    )
                    drawCircle(
                        color = padColor,
                        radius = maxRadius * 0.78f,
                        center = center,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = when (phase) {
                            ReactionPhase.WAIT -> Icons.Filled.HourglassBottom
                            ReactionPhase.GO -> Icons.Filled.Bolt
                            ReactionPhase.TOO_EARLY, ReactionPhase.TOO_SLOW -> Icons.Filled.Warning
                            ReactionPhase.DONE -> Icons.Filled.Check
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = promptTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
