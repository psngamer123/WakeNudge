@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.riyadm.wakenudge.ui.clock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.core.TimeText
import com.riyadm.wakenudge.domain.model.ClockFaceStyle
import com.riyadm.wakenudge.ui.components.AnimatedClockText
import com.riyadm.wakenudge.ui.components.topLevelInsets
import com.riyadm.wakenudge.ui.theme.Blobs
import com.riyadm.wakenudge.ui.theme.ClockType
import com.riyadm.wakenudge.ui.theme.PolygonShape
import com.riyadm.wakenudge.ui.util.Formatters
import com.riyadm.wakenudge.ui.util.rememberIs24Hour
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private enum class SolarPhase { DAWN, DAY, DUSK, NIGHT }

private fun solarPhaseOf(hour: Int): SolarPhase = when (hour) {
    in 5..7 -> SolarPhase.DAWN
    in 8..16 -> SolarPhase.DAY
    in 17..19 -> SolarPhase.DUSK
    else -> SolarPhase.NIGHT
}

private fun utcOffsetLabel(zoned: ZonedDateTime): String {
    val totalSec = zoned.offset.totalSeconds
    if (totalSec == 0) return "UTC"
    val sign = if (totalSec > 0) "+" else "−"
    val absSec = kotlin.math.abs(totalSec)
    val h = absSec / 3600
    val m = (absSec % 3600) / 60
    return if (m == 0) "UTC$sign$h" else "UTC$sign$h:%02d".format(m)
}

@Composable
fun WorldClockScreen(modifier: Modifier = Modifier, viewModel: WorldClockViewModel = hiltViewModel()) {
    val cities by viewModel.cities.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val is24 = rememberIs24Hour(settings.timeFormat)
    val context = LocalContext.current
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var adding by remember { mutableStateOf(false) }
    var offsetHours by remember { mutableFloatStateOf(0f) }

    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000 - value % 1000)
        }
    }
    val scrubbed = Instant.ofEpochMilli(now).plus(offsetHours.toLong(), ChronoUnit.HOURS)
    val local = ZoneId.systemDefault()
    val quickOffsets = remember { listOf(-3, 0, 1, 3, 6, 12, 24) }

    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = topLevelInsets(),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.clock_title)) },
                actions = {
                    FilterChip(
                        selected = settings.showSeconds,
                        onClick = { viewModel.updateSettings { it.copy(showSeconds = !it.showSeconds) } },
                        label = { Text(":ss", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.padding(end = 6.dp).testTag("clock_seconds_chip"),
                    )
                    FilterChip(
                        selected = settings.worldClockStyle == ClockFaceStyle.ANALOG_DIGITAL,
                        onClick = {
                            val next = when (settings.worldClockStyle) {
                                ClockFaceStyle.ANALOG_DIGITAL -> ClockFaceStyle.DIGITAL
                                ClockFaceStyle.DIGITAL -> ClockFaceStyle.COMPACT
                                ClockFaceStyle.COMPACT -> ClockFaceStyle.ANALOG_DIGITAL
                            }
                            viewModel.updateSettings { it.copy(worldClockStyle = next) }
                        },
                        leadingIcon = { Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(stringResource(clockStyleLabel(settings.worldClockStyle)), style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.padding(end = 10.dp).testTag("clock_style_chip"),
                    )
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { adding = true },
                shape = PolygonShape(Blobs.Cookie),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(84.dp).testTag("clock_add_city_fab"),
            ) { Icon(Icons.Filled.Add, stringResource(R.string.clock_add_city), Modifier.size(32.dp)) }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "local-hero") {
                ClockCard(
                    title = stringResource(R.string.clock_local),
                    subtitle = Formatters.fullDate(scrubbed.atZone(local)),
                    zone = local,
                    instant = scrubbed,
                    is24 = is24,
                    showSeconds = settings.showSeconds && offsetHours == 0f,
                    style = settings.worldClockStyle,
                    primary = true,
                    onRemove = null,
                )
            }
            item(key = "plan-ahead") {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.clock_plan_ahead),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            if (offsetHours == 0f) {
                                Text(stringResource(R.string.clock_now), style = MaterialTheme.typography.labelLarge)
                            } else {
                                TextButton(onClick = { offsetHours = 0f }) {
                                    Text(stringResource(R.string.clock_hours_ahead_back, offsetHours.toInt()), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(quickOffsets, key = { it }) { hours ->
                                FilterChip(
                                    selected = offsetHours.toInt() == hours,
                                    onClick = { offsetHours = hours.toFloat() },
                                    label = {
                                        Text(
                                            if (hours == 0) stringResource(R.string.clock_now)
                                            else if (hours > 0) "+${hours}h"
                                            else "${hours}h",
                                        )
                                    },
                                    modifier = Modifier.testTag("clock_jump_$hours"),
                                )
                            }
                        }
                        Slider(
                            value = offsetHours,
                            onValueChange = { offsetHours = Math.round(it).toFloat() },
                            valueRange = -12f..48f,
                            steps = 59,
                            modifier = Modifier.systemGestureExclusion(),
                        )
                    }
                }
            }
            val list = cities
            if (list != null && list.isEmpty()) {
                item(key = "popular-cities") {
                    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.clock_popular), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            WorldClockViewModel.Popular.forEach { id ->
                                AssistChip(onClick = { viewModel.add(id) }, label = { Text(Formatters.cityName(id)) })
                            }
                        }
                    }
                }
            }
            items(list.orEmpty(), key = { it.zoneId }) { city ->
                val zone = runCatching { ZoneId.of(city.zoneId) }.getOrNull() ?: return@items
                val zoned = scrubbed.atZone(zone)
                ClockCard(
                    title = city.label,
                    subtitle = Formatters.relativeDay(context, zoned, scrubbed.atZone(local)) + "  ·  " +
                        Formatters.offsetDifference(context, local, zone, scrubbed) + "  ·  " +
                        Formatters.regionName(city.zoneId),
                    zone = zone,
                    instant = scrubbed,
                    is24 = is24,
                    showSeconds = settings.showSeconds && offsetHours == 0f,
                    style = settings.worldClockStyle,
                    primary = false,
                    onRemove = { viewModel.remove(city.zoneId) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
    if (adding) {
        AddCitySheet(
            zones = viewModel.allZones,
            now = scrubbed,
            is24 = is24,
            onPick = { viewModel.add(it); adding = false },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun ClockCard(
    title: String,
    subtitle: String,
    zone: ZoneId,
    instant: Instant,
    is24: Boolean,
    showSeconds: Boolean,
    style: ClockFaceStyle,
    primary: Boolean,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val zoned = instant.atZone(zone)
    val phase = solarPhaseOf(zoned.hour)
    val (digits, suffix) = TimeText.parts(zoned.toLocalTime(), is24)
    val secondsSuffix = if (showSeconds) ":%02d".format(zoned.second) else ""
    val utcLabel = utcOffsetLabel(zoned)

    val phaseTint = when (phase) {
        SolarPhase.DAWN -> Color(0xFFFF8C42)
        SolarPhase.DAY -> Color(0xFF0EA5E9)
        SolarPhase.DUSK -> Color(0xFF9333EA)
        SolarPhase.NIGHT -> Color(0xFF312E81)
    }
    val phaseIcon = when (phase) {
        SolarPhase.DAWN -> Icons.Outlined.WbTwilight
        SolarPhase.DAY -> Icons.Outlined.LightMode
        SolarPhase.DUSK -> Icons.Outlined.NightsStay
        SolarPhase.NIGHT -> Icons.Outlined.DarkMode
    }
    val phaseLabel = stringResource(
        when (phase) {
            SolarPhase.DAWN -> R.string.clock_phase_dawn
            SolarPhase.DAY -> R.string.clock_phase_day
            SolarPhase.DUSK -> R.string.clock_phase_dusk
            SolarPhase.NIGHT -> R.string.clock_phase_night
        },
    )

    val baseBg = if (primary) scheme.primaryContainer else scheme.surfaceContainerHigh
    val gradient = Brush.horizontalGradient(
        listOf(
            phaseTint.copy(alpha = if (primary) 0.16f else 0.12f),
            Color.Transparent,
        ),
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (primary) 34.dp else 26.dp),
        color = baseBg,
    ) {
        Box(Modifier.background(gradient)) {
            val density = LocalDensity.current
            val stacked = density.fontScale > 1.3f || with(density) { LocalWindowInfo.current.containerSize.width.toDp() } < 380.dp
            val compact = style == ClockFaceStyle.COMPACT && !primary
            val showAnalog = style == ClockFaceStyle.ANALOG_DIGITAL

            val digitalClock: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.Bottom) {
                    val sizeSp = when {
                        primary -> 46f
                        compact -> 32f
                        else -> 38f
                    }
                    AnimatedClockText(
                        digits + secondsSuffix,
                        ClockType.Card.copy(fontSize = TextUnit(sizeSp, TextUnitType.Sp)),
                        spokenText = TimeText.format(zoned.toLocalTime(), is24),
                    )
                    if (suffix.isNotEmpty()) {
                        Text(
                            suffix,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 4.dp, bottom = 5.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = if (compact) 12.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showAnalog) {
                    AnalogClockFace(
                        hour = zoned.hour,
                        minute = zoned.minute,
                        second = if (showSeconds) zoned.second else null,
                        accent = phaseTint,
                        faceColor = scheme.surface.copy(alpha = 0.72f),
                        handColor = scheme.onSurface,
                        modifier = Modifier.size(if (primary) 64.dp else 54.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            title,
                            style = if (primary) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = phaseTint.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(phaseIcon, contentDescription = null, tint = phaseTint, modifier = Modifier.size(12.dp))
                                Text(utcLabel, style = MaterialTheme.typography.labelSmall, color = scheme.onSurface)
                            }
                        }
                    }
                    if (!compact) {
                        Text(
                            "$subtitle · $phaseLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (stacked) digitalClock()
                }
                if (!stacked) digitalClock()
                if (onRemove != null) {
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Outlined.Close, stringResource(R.string.cd_remove_city, title))
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalogClockFace(
    hour: Int,
    minute: Int,
    second: Int?,
    accent: Color,
    faceColor: Color,
    handColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = minOf(size.width, size.height) / 2f - 2.dp.toPx()
        drawCircle(color = faceColor, radius = r, center = c)
        drawCircle(color = accent.copy(alpha = 0.65f), radius = r, center = c, style = Stroke(width = 2.dp.toPx()))

        // 12 hour markers
        for (i in 0 until 12) {
            val angle = (i * 30.0 - 90.0) * PI / 180.0
            val major = i % 3 == 0
            val inner = r - if (major) 6.dp.toPx() else 3.5.dp.toPx()
            val outer = r - 2.dp.toPx()
            drawLine(
                color = handColor.copy(alpha = if (major) 0.7f else 0.35f),
                start = Offset(c.x + (cos(angle) * inner).toFloat(), c.y + (sin(angle) * inner).toFloat()),
                end = Offset(c.x + (cos(angle) * outer).toFloat(), c.y + (sin(angle) * outer).toFloat()),
                strokeWidth = if (major) 2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Hour hand
        val hourAngle = (((hour % 12) + minute / 60.0) * 30.0 - 90.0) * PI / 180.0
        drawLine(
            color = handColor,
            start = c,
            end = Offset(c.x + (cos(hourAngle) * r * 0.50f).toFloat(), c.y + (sin(hourAngle) * r * 0.50f).toFloat()),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Minute hand
        val minAngle = (minute * 6.0 - 90.0) * PI / 180.0
        drawLine(
            color = handColor.copy(alpha = 0.85f),
            start = c,
            end = Offset(c.x + (cos(minAngle) * r * 0.72f).toFloat(), c.y + (sin(minAngle) * r * 0.72f).toFloat()),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Second hand (only when live seconds are shown)
        if (second != null) {
            val secAngle = (second * 6.0 - 90.0) * PI / 180.0
            drawLine(
                color = accent,
                start = c,
                end = Offset(c.x + (cos(secAngle) * r * 0.78f).toFloat(), c.y + (sin(secAngle) * r * 0.78f).toFloat()),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        drawCircle(color = accent, radius = 3.dp.toPx(), center = c)
    }
}

private enum class RegionFilter(val prefix: String?, val labelRes: Int) {
    ALL(null, R.string.mission_cat_all),
    AMERICA("America/", R.string.clock_region_america),
    EUROPE("Europe/", R.string.clock_region_europe),
    ASIA("Asia/", R.string.clock_region_asia),
    PACIFIC("Australia/", R.string.clock_region_pacific),
    AFRICA("Africa/", R.string.clock_region_africa),
}

@Composable
private fun AddCitySheet(
    zones: List<String>,
    now: Instant,
    is24: Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var region by remember { mutableStateOf(RegionFilter.ALL) }
    val results = remember(query, region, zones) {
        val q = query.trim().replace(' ', '_').lowercase()
        val base = when {
            q.isNotEmpty() -> zones.filter { it.lowercase().contains(q) }
            region == RegionFilter.ALL -> WorldClockViewModel.Popular
            else -> zones.filter { it.startsWith(region.prefix.orEmpty()) }
        }
        val regionPrefix = region.prefix
        val regionFiltered = if (regionPrefix != null && q.isNotEmpty()) {
            base.filter { it.startsWith(regionPrefix) }
        } else base
        regionFiltered.take(80)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                label = { Text(stringResource(R.string.clock_search)) },
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(RegionFilter.entries, key = { it.name }) { r ->
                    FilterChip(
                        selected = region == r,
                        onClick = { region = r },
                        label = { Text(stringResource(r.labelRes)) },
                    )
                }
            }
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(results, key = { it }) { id ->
                    val previewTime = remember(id, now, is24) {
                        runCatching { TimeText.format(now.atZone(ZoneId.of(id)).toLocalTime(), is24) }.getOrDefault("")
                    }
                    Surface(
                        onClick = { onPick(id) },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(Formatters.cityName(id), style = MaterialTheme.typography.titleMedium)
                                Text(Formatters.regionName(id), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (previewTime.isNotEmpty()) {
                                Text(previewTime, style = MaterialTheme.typography.titleMedium, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun clockStyleLabel(style: ClockFaceStyle): Int = when (style) {
    ClockFaceStyle.ANALOG_DIGITAL -> R.string.clock_style_analog
    ClockFaceStyle.DIGITAL -> R.string.clock_style_digital
    ClockFaceStyle.COMPACT -> R.string.clock_style_compact
}
