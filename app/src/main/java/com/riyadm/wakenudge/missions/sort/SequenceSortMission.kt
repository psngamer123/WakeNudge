package com.riyadm.wakenudge.missions.sort

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlinx.coroutines.delay

/**
 * Ascending Order challenge: displays a grid of numbers and requires tapping them strictly
 * from lowest to highest across [MissionConfig.count] rounds. Any mistake resets the round.
 */
@Composable
internal fun SequenceSortMission(
    config: MissionConfig,
    onInteraction: () -> Unit,
    onComplete: () -> Unit,
) {
    val haptics = LocalWakeHaptics.current
    val feedback = rememberErrorFeedback()
    val targetRounds = config.count.coerceIn(1, 12)
    val latestComplete by rememberUpdatedState(onComplete)

    val game = remember(targetRounds, config.difficulty) { SequenceSortGame(targetRounds, config.difficulty) }
    var revision by remember(game) { mutableIntStateOf(0) }
    var done by remember(game) { mutableStateOf(false) }
    @Suppress("UNUSED_VARIABLE") val observed = revision

    LaunchedEffect(done) {
        if (done) {
            delay(400)
            latestComplete()
        }
    }

    val currentRound = game.round.coerceAtMost(targetRounds)
    val totalInRound = game.numbers.size.coerceAtLeast(1)
    val tapped = game.tappedValues
    val columns = if (totalInRound >= 9) 3 else 2
    val scheme = MaterialTheme.colorScheme

    MissionScaffold(scrollable = false, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionProgress(
            progress = ((currentRound - 1) + (game.tappedCount.toFloat() / totalInRound)) / targetRounds,
            label = stringResource(R.string.mission_sort_progress, currentRound, targetRounds),
        )
        MissionPrompt(
            title = stringResource(R.string.mission_sort_prompt),
            body = stringResource(R.string.mission_sort_hint, totalInRound - game.tappedCount),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .errorShake(feedback),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            game.numbers.chunked(columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    row.forEach { number ->
                        val cleared = number in tapped
                        val container by animateColorAsState(
                            targetValue = if (cleared) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            animationSpec = WakeMotion.fastEffects(),
                            label = "sortTile$number",
                        )
                        val contentColor = if (cleared) scheme.onPrimaryContainer.copy(alpha = 0.55f) else scheme.onSurface
                        val tileDesc = stringResource(R.string.mission_puzzle_number, number)
                        Surface(
                            onClick = {
                                if (done || cleared) return@Surface
                                onInteraction()
                                when (game.tap(number)) {
                                    SortTapResult.CORRECT -> {
                                        haptics.tick()
                                    }
                                    SortTapResult.ROUND_COMPLETE -> {
                                        haptics.confirm()
                                    }
                                    SortTapResult.GAME_COMPLETE -> {
                                        haptics.confirm()
                                        done = true
                                    }
                                    SortTapResult.WRONG -> {
                                        haptics.reject()
                                        feedback.trigger()
                                    }
                                    SortTapResult.IGNORED -> Unit
                                }
                                revision++
                            },
                            enabled = !cleared && !done,
                            shape = RoundedCornerShape(22.dp),
                            color = container,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (cleared) scheme.primary.copy(alpha = 0.4f) else scheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 68.dp)
                                .testTag("sort_tile_$number")
                                .semantics { contentDescription = tileDesc },
                        ) {
                            Box(
                                modifier = Modifier.padding(12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = number.toString(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = contentColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
