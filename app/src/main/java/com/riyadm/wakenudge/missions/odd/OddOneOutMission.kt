package com.riyadm.wakenudge.missions.odd

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brightness5
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Hexagon
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pentagon
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.missions.ui.MissionProgress
import com.riyadm.wakenudge.missions.ui.MissionPrompt
import com.riyadm.wakenudge.missions.ui.MissionScaffold
import com.riyadm.wakenudge.missions.ui.errorShake
import com.riyadm.wakenudge.missions.ui.rememberErrorFeedback
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlin.random.Random
import kotlinx.coroutines.delay

/** Pure JVM-testable visual perception engine for the Odd-One-Out mission. */
object OddOneOutGame {
    const val PAIR_COUNT = 8

    data class Round(
        val gridSize: Int,
        val pairIndex: Int,
        val oddCell: Int,
        val swapRoles: Boolean,
    ) {
        val totalCells: Int get() = gridSize * gridSize
        fun isOdd(cell: Int): Boolean = cell == oddCell
    }

    fun gridSizeFor(difficulty: Difficulty): Int = when (difficulty) {
        Difficulty.EASY -> 3
        Difficulty.MEDIUM -> 4
        Difficulty.HARD -> 5
    }

    fun nextRound(difficulty: Difficulty, lastPairIndex: Int = -1, random: Random = Random.Default): Round {
        val size = gridSizeFor(difficulty)
        val total = size * size
        var pair = random.nextInt(PAIR_COUNT)
        if (pair == lastPairIndex) pair = (pair + 1) % PAIR_COUNT
        return Round(
            gridSize = size,
            pairIndex = pair,
            oddCell = random.nextInt(total),
            swapRoles = random.nextBoolean(),
        )
    }
}

private val SYMBOL_PAIRS: List<Pair<ImageVector, ImageVector>> = listOf(
    Icons.Filled.Star to Icons.Filled.StarBorder,
    Icons.Filled.Favorite to Icons.Filled.FavoriteBorder,
    Icons.Filled.Hexagon to Icons.Filled.Pentagon,
    Icons.Filled.LightMode to Icons.Filled.Brightness5,
    Icons.Filled.Bolt to Icons.Filled.LocalFireDepartment,
    Icons.Filled.AcUnit to Icons.Filled.FilterVintage,
    Icons.Filled.DarkMode to Icons.Filled.AutoAwesome,
    Icons.Filled.Eco to Icons.Filled.WaterDrop,
)

@Composable
internal fun OddOneOutMission(config: MissionConfig, onInteraction: () -> Unit, onComplete: () -> Unit) {
    val haptics = LocalWakeHaptics.current
    val feedback = rememberErrorFeedback()
    val total = config.count.coerceAtLeast(1)
    var solved by rememberSaveable { mutableIntStateOf(0) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var round by remember(config.difficulty) { mutableStateOf(OddOneOutGame.nextRound(config.difficulty)) }
    var highlightCell by remember { mutableIntStateOf(-1) }
    var advancing by remember { mutableStateOf(false) }

    LaunchedEffect(finished) {
        if (finished) {
            delay(420)
            onComplete()
        }
    }

    LaunchedEffect(advancing) {
        if (advancing) {
            delay(260)
            val next = solved + 1
            solved = next
            if (next >= total) {
                finished = true
            } else {
                round = OddOneOutGame.nextRound(config.difficulty, lastPairIndex = round.pairIndex)
                highlightCell = -1
                advancing = false
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    val pair = SYMBOL_PAIRS[round.pairIndex % SYMBOL_PAIRS.size]
    val normalIcon = if (round.swapRoles) pair.second else pair.first
    val oddIcon = if (round.swapRoles) pair.first else pair.second
    val oddDesc = stringResource(R.string.mission_odd_tile_unique)
    val sameDesc = stringResource(R.string.mission_odd_tile_same)

    MissionScaffold(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionProgress(
            progress = solved.toFloat() / total,
            label = stringResource(R.string.mission_odd_progress, minOf(solved + 1, total), total),
        )
        MissionPrompt(
            title = stringResource(R.string.mission_odd_prompt),
            body = stringResource(R.string.mission_odd_hint),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .errorShake(feedback)
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (r in 0 until round.gridSize) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (c in 0 until round.gridSize) {
                        val cell = r * round.gridSize + c
                        val isOdd = round.isOdd(cell)
                        val isHit = highlightCell == cell
                        val container by animateColorAsState(
                            when {
                                isHit -> scheme.tertiaryContainer
                                else -> scheme.surfaceContainerHigh
                            },
                            WakeMotion.fastEffects(),
                            label = "oddTile",
                        )
                        val iconTint by animateColorAsState(
                            when {
                                isHit -> scheme.onTertiaryContainer
                                isOdd && config.difficulty == Difficulty.EASY -> scheme.tertiary
                                else -> scheme.primary
                            },
                            WakeMotion.fastEffects(),
                            label = "oddTint",
                        )
                        Surface(
                            onClick = {
                                if (finished || advancing) return@Surface
                                onInteraction()
                                if (isOdd) {
                                    haptics.confirm()
                                    highlightCell = cell
                                    advancing = true
                                } else {
                                    haptics.reject()
                                    feedback.trigger()
                                }
                            },
                            shape = RoundedCornerShape(if (round.gridSize >= 5) 14.dp else 20.dp),
                            color = container,
                            border = if (isHit) BorderStroke(2.dp, scheme.tertiary) else null,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .semantics { contentDescription = if (isOdd) oddDesc else sameDesc }
                                .testTag("odd_cell_$cell"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isOdd) oddIcon else normalIcon,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(if (round.gridSize >= 5) 26.dp else 34.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
