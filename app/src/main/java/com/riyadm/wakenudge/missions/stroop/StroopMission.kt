package com.riyadm.wakenudge.missions.stroop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.missions.ui.MissionProgress
import com.riyadm.wakenudge.missions.ui.MissionPrompt
import com.riyadm.wakenudge.missions.ui.MissionScaffold
import com.riyadm.wakenudge.missions.ui.errorShake
import com.riyadm.wakenudge.missions.ui.overlay
import com.riyadm.wakenudge.missions.ui.rememberErrorFeedback
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import kotlinx.coroutines.delay

/**
 * Stroop Color Trap mission: displays a color word painted in a conflicting ink color and asks
 * the player to tap either the INK color or the WORD meaning depending on the round prompt.
 */
@Composable
internal fun StroopMission(
    config: MissionConfig,
    onInteraction: () -> Unit,
    onComplete: () -> Unit,
) {
    val haptics = LocalWakeHaptics.current
    val feedback = rememberErrorFeedback()
    val targetRounds = config.count.coerceIn(1, 20)
    val latestComplete by rememberUpdatedState(onComplete)

    val game = remember(targetRounds, config.difficulty) { StroopGame(targetRounds, config.difficulty) }
    var solved by remember(game) { mutableIntStateOf(game.solved) }
    var round by remember(game) { mutableStateOf(game.current) }
    var done by remember(game) { mutableStateOf(false) }

    LaunchedEffect(done) {
        if (done) {
            delay(400)
            latestComplete()
        }
    }

    val promptTitle = when (round.mode) {
        StroopPromptMode.INK_COLOR -> stringResource(R.string.mission_stroop_ask_ink)
        StroopPromptMode.WORD_MEANING -> stringResource(R.string.mission_stroop_ask_word)
    }
    val promptBody = when (round.mode) {
        StroopPromptMode.INK_COLOR -> stringResource(R.string.mission_stroop_hint_ink)
        StroopPromptMode.WORD_MEANING -> stringResource(R.string.mission_stroop_hint_word)
    }
    val wordName = stringResource(stroopLabelRes(round.word))
    val inkName = stringResource(stroopLabelRes(round.ink))
    val inkColor = stroopDisplayColor(round.ink)

    MissionScaffold(scrollable = false, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionProgress(
            progress = solved.toFloat() / targetRounds,
            label = stringResource(R.string.mission_stroop_progress, solved, targetRounds),
        )
        MissionPrompt(title = promptTitle, body = promptBody)

        Surface(
            shape = RoundedCornerShape(32.dp),
            color = Color(0xFF141821),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .errorShake(feedback)
                .semantics {
                    contentDescription = "$promptTitle. $wordName ($inkName)"
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(feedback.overlay())
                    .padding(vertical = 32.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = wordName.uppercase(),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = inkColor,
                    textAlign = TextAlign.Center,
                    letterSpacing = 2.sp,
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            round.choices.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    row.forEach { choice ->
                        val label = stringResource(stroopLabelRes(choice))
                        val swatch = stroopDisplayColor(choice)
                        Surface(
                            onClick = {
                                if (done) return@Surface
                                onInteraction()
                                when (game.submit(choice)) {
                                    StroopSubmitResult.CORRECT -> {
                                        haptics.tick()
                                        solved = game.solved
                                        round = game.current
                                    }
                                    StroopSubmitResult.COMPLETE -> {
                                        haptics.confirm()
                                        solved = game.solved
                                        done = true
                                    }
                                    StroopSubmitResult.WRONG -> {
                                        haptics.reject()
                                        feedback.trigger()
                                        solved = game.solved
                                        round = game.current
                                    }
                                }
                            },
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.5.dp, swatch.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 60.dp)
                                .testTag("stroop_choice_${choice.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            ) {
                                Box(Modifier.size(18.dp).clip(CircleShape).background(swatch))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun stroopLabelRes(color: StroopColor): Int = when (color) {
    StroopColor.RED -> R.string.mission_stroop_red
    StroopColor.BLUE -> R.string.mission_stroop_blue
    StroopColor.GREEN -> R.string.mission_stroop_green
    StroopColor.YELLOW -> R.string.mission_stroop_yellow
    StroopColor.PURPLE -> R.string.mission_stroop_purple
    StroopColor.ORANGE -> R.string.mission_stroop_orange
}

private fun stroopDisplayColor(color: StroopColor): Color = when (color) {
    StroopColor.RED -> Color(0xFFEF4444)
    StroopColor.BLUE -> Color(0xFF3B82F6)
    StroopColor.GREEN -> Color(0xFF22C55E)
    StroopColor.YELLOW -> Color(0xFFFACC15)
    StroopColor.PURPLE -> Color(0xFFA855F7)
    StroopColor.ORANGE -> Color(0xFFF97316)
}
