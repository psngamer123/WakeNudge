package com.riyadm.wakenudge.missions.logic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.missions.ui.MissionProgress
import com.riyadm.wakenudge.missions.ui.MissionPrompt
import com.riyadm.wakenudge.missions.ui.MissionScaffold
import com.riyadm.wakenudge.missions.ui.errorShake
import com.riyadm.wakenudge.missions.ui.rememberErrorFeedback
import com.riyadm.wakenudge.missions.ui.tint
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlin.random.Random
import kotlinx.coroutines.delay

/** Pure JVM-testable True/False mental math verifier for rapid cognitive wake-up. */
object EquationCheckGame {
    data class Equation(
        val expression: String,
        val displayedAnswer: Int,
        val exactAnswer: Int,
    ) {
        val isTrue: Boolean get() = displayedAnswer == exactAnswer
        val formatted: String get() = "$expression = $displayedAnswer"
    }

    fun nextEquation(difficulty: Difficulty, random: Random = Random.Default): Equation {
        val (expr, exact) = when (difficulty) {
            Difficulty.EASY -> {
                val a = random.nextInt(4, 22)
                val b = random.nextInt(3, 18)
                if (random.nextBoolean()) "$a + $b" to (a + b)
                else {
                    val hi = maxOf(a, b) + 3
                    val lo = minOf(a, b)
                    "$hi − $lo" to (hi - lo)
                }
            }
            Difficulty.MEDIUM -> {
                when (random.nextInt(3)) {
                    0 -> {
                        val a = random.nextInt(14, 58)
                        val b = random.nextInt(12, 47)
                        "$a + $b" to (a + b)
                    }
                    1 -> {
                        val a = random.nextInt(35, 92)
                        val b = random.nextInt(11, 34)
                        "$a − $b" to (a - b)
                    }
                    else -> {
                        val a = random.nextInt(3, 12)
                        val b = random.nextInt(3, 10)
                        "$a × $b" to (a * b)
                    }
                }
            }
            Difficulty.HARD -> {
                when (random.nextInt(3)) {
                    0 -> {
                        val a = random.nextInt(6, 15)
                        val b = random.nextInt(4, 13)
                        val c = random.nextInt(5, 25)
                        "$a × $b + $c" to (a * b + c)
                    }
                    1 -> {
                        val a = random.nextInt(48, 130)
                        val b = random.nextInt(19, 64)
                        "$a + $b" to (a + b)
                    }
                    else -> {
                        val a = random.nextInt(70, 165)
                        val b = random.nextInt(23, 68)
                        "$a − $b" to (a - b)
                    }
                }
            }
        }
        val makeTrue = random.nextBoolean()
        val shown = if (makeTrue) {
            exact
        } else {
            val offsets = when (difficulty) {
                Difficulty.EASY -> intArrayOf(-3, -2, -1, 1, 2, 3)
                Difficulty.MEDIUM -> intArrayOf(-4, -2, -1, 1, 2, 10)
                Difficulty.HARD -> intArrayOf(-2, -1, 1, 2, -10, 10)
            }
            val delta = offsets[random.nextInt(offsets.size)]
            (exact + delta).takeIf { it != exact } ?: (exact + 1)
        }
        return Equation(expression = expr, displayedAnswer = shown, exactAnswer = exact)
    }

    fun evaluate(equation: Equation, userSaysTrue: Boolean): Boolean = equation.isTrue == userSaysTrue
}

@Composable
internal fun EquationCheckMission(config: MissionConfig, onInteraction: () -> Unit, onComplete: () -> Unit) {
    val haptics = LocalWakeHaptics.current
    val feedback = rememberErrorFeedback()
    val total = config.count.coerceAtLeast(1)
    var solved by rememberSaveable { mutableIntStateOf(0) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var equation by remember(config.difficulty) { mutableStateOf(EquationCheckGame.nextEquation(config.difficulty)) }
    var wrongPenaltyNotice by remember { mutableStateOf(false) }

    LaunchedEffect(finished) {
        if (finished) {
            delay(420)
            onComplete()
        }
    }

    val scheme = MaterialTheme.colorScheme
    fun answer(saysTrue: Boolean) {
        if (finished) return
        onInteraction()
        if (EquationCheckGame.evaluate(equation, saysTrue)) {
            wrongPenaltyNotice = false
            val next = solved + 1
            solved = next
            if (next >= total) {
                haptics.confirm()
                finished = true
            } else {
                haptics.tick()
                equation = EquationCheckGame.nextEquation(config.difficulty)
            }
        } else {
            haptics.reject()
            feedback.trigger()
            if (config.difficulty != Difficulty.EASY && solved > 0) {
                solved = (solved - 1).coerceAtLeast(0)
                wrongPenaltyNotice = true
            }
            equation = EquationCheckGame.nextEquation(config.difficulty)
        }
    }

    MissionScaffold(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        MissionProgress(
            progress = solved.toFloat() / total,
            label = stringResource(R.string.mission_equation_progress, minOf(solved + 1, total), total),
        )
        MissionPrompt(
            title = stringResource(R.string.mission_equation_prompt),
            body = stringResource(
                if (wrongPenaltyNotice) R.string.mission_equation_wrong_penalty else R.string.mission_equation_hint,
            ),
        )
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = feedback.tint(scheme.surfaceContainerHigh),
            border = BorderStroke(1.5.dp, scheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .errorShake(feedback)
                .padding(vertical = 8.dp),
        ) {
            AnimatedContent(
                targetState = equation.formatted,
                transitionSpec = {
                    (scaleIn(WakeMotion.fastSpatial(), initialScale = 0.92f) + fadeIn()) togetherWith
                        (scaleOut(targetScale = 0.92f) + fadeOut())
                },
                label = "equationCard",
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = scheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 34.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                onClick = { answer(false) },
                enabled = !finished,
                shape = RoundedCornerShape(26.dp),
                color = scheme.errorContainer,
                modifier = Modifier.weight(1f).height(88.dp).testTag("equation_false_btn"),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(12.dp),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = scheme.onErrorContainer, modifier = Modifier.size(30.dp))
                    Text(
                        text = stringResource(R.string.mission_equation_false),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onErrorContainer,
                    )
                }
            }
            Surface(
                onClick = { answer(true) },
                enabled = !finished,
                shape = RoundedCornerShape(26.dp),
                color = scheme.primaryContainer,
                modifier = Modifier.weight(1f).height(88.dp).testTag("equation_true_btn"),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(12.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(30.dp))
                    Text(
                        text = stringResource(R.string.mission_equation_true),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}
