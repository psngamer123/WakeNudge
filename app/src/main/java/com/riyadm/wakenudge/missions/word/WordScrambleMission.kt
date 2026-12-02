@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.riyadm.wakenudge.missions.word

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

/** Pure JVM-testable engine for the Word Scramble wake-up mission. */
object WordScrambleGame {
    val FALLBACK_WORDS: List<String> = listOf(
        "WAKE", "DAWN", "RISE", "SUN", "MIND", "MOVE", "GLOW", "DAY",
        "FOCUS", "AWAKE", "SHINE", "FRESH", "START", "SPARK", "LIGHT", "BRAIN",
        "MORNING", "SUNRISE", "ENERGY", "STRETCH", "BALANCE", "CLARITY", "VICTORY",
    )

    data class Round(val target: String, val scrambled: List<Char>)

    fun lengthRangeFor(difficulty: Difficulty): IntRange = when (difficulty) {
        Difficulty.EASY -> 4..5
        Difficulty.MEDIUM -> 5..6
        Difficulty.HARD -> 6..9
    }

    fun pickWord(pool: List<String>, difficulty: Difficulty, exclude: Set<String> = emptySet(), random: Random = Random.Default): String {
        val cleaned = pool.map { it.trim().uppercase() }.filter { it.length >= 3 }.distinct()
        val effective = cleaned.ifEmpty { FALLBACK_WORDS }
        val range = lengthRangeFor(difficulty)
        val byDiff = effective.filter { it.length in range && it !in exclude }
        val fallbackDiff = effective.filter { it.length in range }
        val remaining = effective.filter { it !in exclude }
        val candidates = when {
            byDiff.isNotEmpty() -> byDiff
            remaining.isNotEmpty() -> remaining
            fallbackDiff.isNotEmpty() -> fallbackDiff
            else -> effective
        }
        return candidates[random.nextInt(candidates.size)]
    }

    fun scramble(word: String, random: Random = Random.Default): List<Char> {
        val chars = word.uppercase().toList()
        if (chars.distinct().size <= 1) return chars
        repeat(12) {
            val shuffled = chars.shuffled(random)
            if (shuffled != chars) return shuffled
        }
        return chars.drop(1) + chars.first()
    }

    fun nextRound(pool: List<String>, difficulty: Difficulty, exclude: Set<String> = emptySet(), random: Random = Random.Default): Round {
        val target = pickWord(pool, difficulty, exclude, random)
        return Round(target = target, scrambled = scramble(target, random))
    }

    fun isSolved(target: String, selectedIndices: List<Int>, scrambled: List<Char>): Boolean {
        if (selectedIndices.size != target.length) return false
        val built = buildString {
            for (idx in selectedIndices) {
                if (idx !in scrambled.indices) return false
                append(scrambled[idx])
            }
        }
        return built.equals(target, ignoreCase = true)
    }
}

@Composable
internal fun WordScrambleMission(config: MissionConfig, onInteraction: () -> Unit, onComplete: () -> Unit) {
    val haptics = LocalWakeHaptics.current
    val feedback = rememberErrorFeedback()
    val pool = stringArrayResource(R.array.mission_word_scramble_words).toList()
    val total = config.count.coerceAtLeast(1)
    var solved by rememberSaveable { mutableIntStateOf(0) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var usedWords by remember { mutableStateOf(emptySet<String>()) }
    var round by remember(config.difficulty, pool) {
        mutableStateOf(WordScrambleGame.nextRound(pool, config.difficulty))
    }
    var picked by remember { mutableStateOf<List<Int>>(emptyList()) }
    var roundSuccess by remember { mutableStateOf(false) }

    LaunchedEffect(finished) {
        if (finished) {
            delay(450)
            onComplete()
        }
    }

    LaunchedEffect(picked, round) {
        if (finished || roundSuccess) return@LaunchedEffect
        if (picked.size == round.target.length) {
            if (WordScrambleGame.isSolved(round.target, picked, round.scrambled)) {
                roundSuccess = true
                haptics.confirm()
                delay(320)
                val nextSolved = solved + 1
                solved = nextSolved
                if (nextSolved >= total) {
                    finished = true
                } else {
                    val nextUsed = usedWords + round.target
                    usedWords = nextUsed
                    round = WordScrambleGame.nextRound(pool, config.difficulty, exclude = nextUsed)
                    picked = emptyList()
                    roundSuccess = false
                }
            } else {
                haptics.reject()
                feedback.trigger()
                delay(360)
                picked = emptyList()
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    MissionScaffold(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        MissionProgress(
            progress = solved.toFloat() / total,
            label = stringResource(R.string.mission_word_progress, minOf(solved + 1, total), total),
        )
        MissionPrompt(
            title = stringResource(R.string.mission_word_prompt),
            body = stringResource(R.string.mission_word_hint, round.target.first().toString()),
        )

        // Answer slots
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .errorShake(feedback)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(round.target.length) { slotIndex ->
                val charIdx = picked.getOrNull(slotIndex)
                val letter = charIdx?.let { round.scrambled.getOrNull(it) }
                val slotColor by animateColorAsState(
                    when {
                        roundSuccess -> scheme.tertiaryContainer
                        letter != null -> scheme.primaryContainer
                        else -> scheme.surfaceContainerHigh
                    },
                    WakeMotion.fastEffects(),
                    label = "slotColor",
                )
                Surface(
                    onClick = {
                        if (!finished && !roundSuccess && charIdx != null) {
                            haptics.tick()
                            onInteraction()
                            picked = picked.filterNot { it == charIdx }
                        }
                    },
                    enabled = letter != null && !finished && !roundSuccess,
                    shape = RoundedCornerShape(16.dp),
                    color = slotColor,
                    border = BorderStroke(
                        width = if (letter != null) 2.dp else 1.dp,
                        color = if (roundSuccess) scheme.tertiary else if (letter != null) scheme.primary else scheme.outlineVariant,
                    ),
                    modifier = Modifier.size(50.dp).testTag("word_slot_$slotIndex"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = letter?.toString() ?: if (slotIndex == 0 && picked.isEmpty()) round.target.first().toString() else "",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                roundSuccess -> scheme.onTertiaryContainer
                                letter != null -> scheme.onPrimaryContainer
                                else -> scheme.onSurfaceVariant.copy(alpha = 0.25f)
                            },
                        )
                    }
                }
            }
        }

        // Scrambled letter tiles
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            round.scrambled.forEachIndexed { idx, ch ->
                val used = idx in picked
                val scale by animateFloatAsState(if (used) 0.85f else 1f, WakeMotion.fastSpatial(), label = "tileScale")
                Surface(
                    onClick = {
                        if (!finished && !roundSuccess && !used) {
                            haptics.tick()
                            onInteraction()
                            picked = picked + idx
                        }
                    },
                    enabled = !used && !finished && !roundSuccess,
                    shape = RoundedCornerShape(18.dp),
                    color = if (used) scheme.surfaceContainerLowest else scheme.secondaryContainer,
                    tonalElevation = if (used) 0.dp else 3.dp,
                    modifier = Modifier
                        .size(58.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            alpha = if (used) 0.32f else 1f
                        }
                        .testTag("word_tile_$idx"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = ch.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        // Utility row: backspace, clear, shuffle
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = {
                    if (picked.isNotEmpty() && !roundSuccess) {
                        haptics.tick()
                        onInteraction()
                        picked = picked.dropLast(1)
                    }
                },
                enabled = picked.isNotEmpty() && !finished && !roundSuccess,
                modifier = Modifier.size(52.dp).testTag("word_backspace"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = stringResource(R.string.cd_backspace))
            }
            FilledTonalIconButton(
                onClick = {
                    if (picked.isNotEmpty() && !roundSuccess) {
                        haptics.tick()
                        onInteraction()
                        picked = emptyList()
                    }
                },
                enabled = picked.isNotEmpty() && !finished && !roundSuccess,
                modifier = Modifier.size(52.dp).testTag("word_clear"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_reset))
            }
            FilledTonalIconButton(
                onClick = {
                    if (!roundSuccess) {
                        haptics.tick()
                        onInteraction()
                        picked = emptyList()
                        round = round.copy(scrambled = WordScrambleGame.scramble(round.target))
                    }
                },
                enabled = !finished && !roundSuccess,
                modifier = Modifier.size(52.dp).testTag("word_shuffle"),
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = stringResource(R.string.mission_word_shuffle))
            }
        }
    }
}
