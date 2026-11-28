package com.riyadm.wakenudge.missions.rhythm

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.missions.ui.MissionProgress
import com.riyadm.wakenudge.missions.ui.MissionPrompt
import com.riyadm.wakenudge.missions.ui.MissionScaffold
import com.riyadm.wakenudge.missions.ui.errorShake
import com.riyadm.wakenudge.missions.ui.rememberErrorFeedback
import com.riyadm.wakenudge.ui.components.rememberReduceMotion
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlin.random.Random
import kotlinx.coroutines.delay

private enum class RhythmPhase { WATCH, INPUT, WRONG, DONE }

private val PAD_TONES = intArrayOf(
    ToneGenerator.TONE_DTMF_1,
    ToneGenerator.TONE_DTMF_4,
    ToneGenerator.TONE_DTMF_7,
    ToneGenerator.TONE_DTMF_9,
)

/**
 * Rhythm Wake mission ("Despierta ritmos"): plays an animated 4-pad tempo pattern and asks the user
 * to repeat it beat for beat across [MissionConfig.count] rounds.
 */
@Composable
internal fun RhythmMission(
    config: MissionConfig,
    onInteraction: () -> Unit,
    onComplete: () -> Unit,
) {
    val haptics = LocalWakeHaptics.current
    val reduceMotion = rememberReduceMotion()
    val feedback = rememberErrorFeedback()
    val rounds = config.count.coerceIn(1, 6)
    val latestComplete by rememberUpdatedState(onComplete)

    var round by rememberSaveable { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(RhythmPhase.WATCH) }
    var activePad by remember { mutableIntStateOf(-1) }
    var inputIndex by remember { mutableIntStateOf(0) }
    var replaySeed by remember { mutableIntStateOf(0) }

    val toneGen = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 65) }.getOrNull()
    }
    DisposableEffect(toneGen) {
        onDispose { runCatching { toneGen?.release() } }
    }

    val sequence = remember(round, config.difficulty) {
        val len = when (config.difficulty) {
            Difficulty.EASY -> 3 + round / 2
            Difficulty.MEDIUM -> 4 + round / 2
            Difficulty.HARD -> 5 + round / 2
        }
        val rng = Random(System.currentTimeMillis() + round * 31L)
        List(len) { rng.nextInt(4) }
    }

    val stepMs = when (config.difficulty) {
        Difficulty.EASY -> 520L
        Difficulty.MEDIUM -> 400L
        Difficulty.HARD -> 300L
    }

    LaunchedEffect(round, replaySeed) {
        if (round >= rounds) return@LaunchedEffect
        phase = RhythmPhase.WATCH
        inputIndex = 0
        activePad = -1
        delay(450)
        for (pad in sequence) {
            activePad = pad
            haptics.tick()
            runCatching { toneGen?.startTone(PAD_TONES[pad], 150) }
            delay(stepMs)
            activePad = -1
            delay((stepMs * 0.35f).toLong())
        }
        phase = RhythmPhase.INPUT
    }

    LaunchedEffect(phase) {
        if (phase == RhythmPhase.DONE) {
            delay(450)
            latestComplete()
        }
    }

    fun onPadTap(pad: Int) {
        if (phase != RhythmPhase.INPUT) return
        onInteraction()
        activePad = pad
        runCatching { toneGen?.startTone(PAD_TONES[pad], 130) }
        if (sequence[inputIndex] == pad) {
            haptics.tick()
            inputIndex++
            if (inputIndex >= sequence.size) {
                if (round + 1 >= rounds) {
                    haptics.confirm()
                    phase = RhythmPhase.DONE
                } else {
                    haptics.confirm()
                    round++
                }
            }
        } else {
            haptics.reject()
            feedback.trigger()
            phase = RhythmPhase.WRONG
            replaySeed++
        }
    }

    LaunchedEffect(activePad, phase) {
        if (phase == RhythmPhase.INPUT && activePad >= 0) {
            delay(180)
            activePad = -1
        }
    }

    val scheme = MaterialTheme.colorScheme
    val padBaseColors = listOf(
        scheme.primaryContainer,
        scheme.secondaryContainer,
        scheme.tertiaryContainer,
        scheme.primary.copy(alpha = 0.22f),
    )
    val padActiveColors = listOf(
        scheme.primary,
        scheme.secondary,
        scheme.tertiary,
        scheme.error,
    )

    val statusText = when (phase) {
        RhythmPhase.WATCH -> stringResource(R.string.mission_rhythm_watch)
        RhythmPhase.INPUT -> stringResource(R.string.mission_rhythm_your_turn, sequence.size - inputIndex)
        RhythmPhase.WRONG -> stringResource(R.string.mission_rhythm_wrong)
        RhythmPhase.DONE -> stringResource(R.string.mission_focus_done)
    }

    MissionScaffold(scrollable = false, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionProgress(
            progress = round.toFloat() / rounds,
            label = stringResource(R.string.mission_rhythm_round, minOf(round + 1, rounds), rounds),
        )
        MissionPrompt(
            title = stringResource(R.string.mission_rhythm_prompt),
            body = statusText,
        )
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val side = minOf(maxWidth, maxHeight).coerceAtMost(360.dp)
            val gap = 14.dp
            val padSize = (side - gap) / 2
            Column(
                Modifier.size(side).errorShake(feedback),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                for (row in 0..1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (col in 0..1) {
                            val idx = row * 2 + col
                            RhythmPad(
                                index = idx,
                                size = padSize,
                                lit = activePad == idx,
                                enabled = phase == RhythmPhase.INPUT,
                                reduceMotion = reduceMotion,
                                idleColor = padBaseColors[idx],
                                activeColor = padActiveColors[idx],
                                onTap = { onPadTap(idx) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RhythmPad(
    index: Int,
    size: Dp,
    lit: Boolean,
    enabled: Boolean,
    reduceMotion: Boolean,
    idleColor: Color,
    activeColor: Color,
    onTap: () -> Unit,
) {
    val bg by animateColorAsState(if (lit) activeColor else idleColor, WakeMotion.fastEffects(), label = "padBg")
    val scale by animateFloatAsState(
        targetValue = if (lit && !reduceMotion) 1.06f else 1f,
        animationSpec = WakeMotion.fastSpatial(),
        label = "padScale",
    )
    val label = stringResource(R.string.mission_rhythm_pad_named, index + 1)
    Box(
        Modifier
            .size(size)
            .scale(scale)
            .clip(RoundedCornerShape(28.dp))
            .background(bg)
            .testTag("rhythm_pad_$index")
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onTap)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = when {
                lit -> Icons.Filled.GraphicEq
                index % 2 == 0 -> Icons.Filled.MusicNote
                else -> Icons.Filled.TouchApp
            },
            contentDescription = null,
            tint = if (lit) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(36.dp).padding(4.dp),
        )
    }
}
