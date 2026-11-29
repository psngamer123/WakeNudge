package com.riyadm.wakenudge.ui.sleeptrack

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.sleep.SleepScore
import com.riyadm.wakenudge.domain.sleep.SleepScoreBand
import com.riyadm.wakenudge.ui.theme.WakeMotion

@StringRes
fun sleepScoreBandRes(band: SleepScoreBand): Int = when (band) {
    SleepScoreBand.EXCELLENT -> R.string.sleeptrack_score_excellent
    SleepScoreBand.GOOD -> R.string.sleeptrack_score_good
    SleepScoreBand.FAIR -> R.string.sleeptrack_score_fair
    SleepScoreBand.LOW -> R.string.sleeptrack_score_low
}

@Composable
@ReadOnlyComposable
fun sleepScoreColor(score: Int): Color {
    val scheme = MaterialTheme.colorScheme
    return when (SleepScore.band(score)) {
        SleepScoreBand.EXCELLENT -> scheme.primary
        SleepScoreBand.GOOD -> scheme.secondary
        SleepScoreBand.FAIR -> scheme.tertiary
        SleepScoreBand.LOW -> scheme.error
    }
}

@Composable
fun SleepScoreRing(
    score: Int,
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    strokeWidth: Dp = 6.dp,
) {
    val clamped = score.coerceIn(0, 100)
    val accent = sleepScoreColor(clamped)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val sweep by animateFloatAsState(
        targetValue = (clamped / 100f) * 360f,
        animationSpec = WakeMotion.defaultEffects(),
        label = "sleepScoreSweep",
    )
    val bandText = stringResource(sleepScoreBandRes(SleepScore.band(clamped)))
    val desc = stringResource(R.string.sleeptrack_score_desc, clamped, bandText)
    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                style = stroke,
            )
        }
        Text(
            text = "$clamped",
            style = if (size >= 64.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun SleepScoreCard(
    score: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val bandText = stringResource(sleepScoreBandRes(SleepScore.band(score)))
    val accent = sleepScoreColor(score)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SleepScoreRing(score = score)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = bandText,
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = modifier.fillMaxWidth(),
            content = content,
        )
    } else {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = modifier.fillMaxWidth(),
            content = content,
        )
    }
}

@Composable
fun SleepScorePill(score: Int?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    if (score == null) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = scheme.surfaceContainerHighest,
            modifier = modifier,
        ) {
            Text(
                text = stringResource(R.string.sleeptrack_none_value),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    } else {
        val accent = sleepScoreColor(score)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = accent.copy(alpha = 0.15f),
            modifier = modifier,
        ) {
            Text(
                text = stringResource(R.string.sleeptrack_score_value, score),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}
