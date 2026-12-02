package com.riyadm.wakenudge.ui.settings

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.core.LocaleHelper
import com.riyadm.wakenudge.domain.model.AlarmWallpaper
import com.riyadm.wakenudge.domain.model.AudioRoute
import com.riyadm.wakenudge.domain.model.ExpressiveTheme
import com.riyadm.wakenudge.domain.model.ThemeMode
import com.riyadm.wakenudge.domain.model.TimeFormat
import com.riyadm.wakenudge.domain.model.WeekStart
import com.riyadm.wakenudge.ui.components.ChipChoiceRow
import com.riyadm.wakenudge.ui.components.SectionTitle
import com.riyadm.wakenudge.ui.components.SettingsGroup
import com.riyadm.wakenudge.ui.components.SliderRow
import com.riyadm.wakenudge.ui.components.SwitchRow
import com.riyadm.wakenudge.ui.components.ValueRow
import com.riyadm.wakenudge.ui.edit.AlarmWallpaperPickerRow
import com.riyadm.wakenudge.ui.edit.BackupSoundPickerRow
import com.riyadm.wakenudge.ui.edit.SoundPickerSheet
import com.riyadm.wakenudge.ui.edit.rememberSoundTitle
import kotlin.math.roundToInt

/** A settings sub-screen: back arrow, title, and a list of grouped rows. */
@Composable
fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    intro: String? = null,
    content: LazyListScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (intro != null) {
                item { Text(intro, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) }
            }
            content()
        }
    }
}

/** Theme, colours, clock format and haptics: how the app looks and reads, nothing about how alarms behave. */
@Composable
fun AppearanceSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val s = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    SettingsPage(stringResource(R.string.settings_appearance_page), onBack, modifier) {
        item {
            SectionTitle(stringResource(R.string.settings_appearance))
            SettingsGroup {
                item { shape ->
                    ChipChoiceRow(
                        title = stringResource(R.string.settings_theme), options = ThemeMode.entries.toList(), selected = s.themeMode,
                        onSelect = { m -> viewModel.update { it.copy(themeMode = m) } },
                        optionLabel = { stringResource(themeLabel(it)) }, shape = shape,
                    )
                }
                item { shape ->
                    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.theme_expressive_title), style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(ExpressiveTheme.entries, key = { it.name }) { preset ->
                                    val selected = s.expressiveTheme == preset
                                    val (primarySwatch, accentSwatch) = presetSwatchColors(preset)
                                    Surface(
                                        onClick = { viewModel.update { it.copy(expressiveTheme = preset) } },
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                        modifier = Modifier.testTag("theme_preset_${preset.name.lowercase()}"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(Modifier.size(22.dp).clip(CircleShape).background(primarySwatch), contentAlignment = Alignment.BottomEnd) {
                                                Box(Modifier.size(10.dp).clip(CircleShape).background(accentSwatch))
                                            }
                                            Text(
                                                text = stringResource(expressivePresetLabel(preset)),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    item { shape ->
                        SwitchRow(
                            title = stringResource(R.string.settings_dynamic), subtitle = stringResource(R.string.settings_dynamic_hint),
                            checked = s.dynamicColor, onCheckedChange = { on -> viewModel.update { it.copy(dynamicColor = on) } }, shape = shape,
                        )
                    }
                }
                item { shape ->
                    SwitchRow(
                        title = stringResource(R.string.settings_haptics), subtitle = stringResource(R.string.settings_haptics_hint),
                        checked = s.haptics, onCheckedChange = { on -> viewModel.update { it.copy(haptics = on) } }, shape = shape,
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.section_alarm_wallpapers))
            SettingsGroup {
                item { shape ->
                    AlarmWallpaperPickerRow(
                        selected = s.alarmWallpaper,
                        customPhotoUri = s.customWallpaperUri,
                        enabled = true,
                        shape = shape,
                        onSelectWallpaper = { wp -> viewModel.update { it.copy(alarmWallpaper = wp) } },
                        onPickCustomPhoto = { uri -> viewModel.update { it.copy(alarmWallpaper = AlarmWallpaper.CUSTOM_PHOTO, customWallpaperUri = uri) } },
                    )
                }
                item { shape ->
                    SwitchRow(
                        title = stringResource(R.string.opt_snooze_wallpaper),
                        subtitle = stringResource(R.string.opt_snooze_wallpaper_hint),
                        checked = s.snoozeWallpaperEnabled,
                        onCheckedChange = { on -> viewModel.update { it.copy(snoozeWallpaperEnabled = on) } },
                        shape = shape,
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.settings_language))
            SettingsGroup {
                item { shape ->
                    ChipChoiceRow(
                        title = stringResource(R.string.settings_language),
                        subtitle = stringResource(R.string.settings_language_hint),
                        options = LocaleHelper.SUPPORTED_TAGS,
                        selected = s.languageTag.takeIf { it in LocaleHelper.SUPPORTED_TAGS } ?: "",
                        onSelect = { tag ->
                            viewModel.update { it.copy(languageTag = tag) }
                            LocaleHelper.apply(context as? Activity, tag)
                        },
                        optionLabel = { stringResource(languageLabel(it)) },
                        shape = shape,
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.settings_format))
            SettingsGroup {
                item { shape ->
                    ChipChoiceRow(
                        title = stringResource(R.string.settings_time_format), options = TimeFormat.entries.toList(), selected = s.timeFormat,
                        onSelect = { f -> viewModel.update { it.copy(timeFormat = f) } },
                        optionLabel = { stringResource(timeFormatLabel(it)) }, shape = shape,
                    )
                }
                item { shape ->
                    ChipChoiceRow(
                        title = stringResource(R.string.settings_week_start), options = WeekStart.entries.toList(), selected = s.weekStart,
                        onSelect = { w -> viewModel.update { it.copy(weekStart = w) } },
                        optionLabel = { stringResource(weekStartLabel(it)) }, shape = shape,
                    )
                }
            }
        }
    }
}

private fun presetSwatchColors(preset: ExpressiveTheme): Pair<Color, Color> = when (preset) {
    ExpressiveTheme.DEFAULT -> Color(0xFF5646C4) to Color(0xFF9A4524)
    ExpressiveTheme.SUNRISE_CORAL -> Color(0xFFD84315) to Color(0xFFB36B00)
    ExpressiveTheme.AURORA_VIOLET -> Color(0xFF7B2CBF) to Color(0xFF006A6A)
    ExpressiveTheme.OCEAN_TEAL -> Color(0xFF00677F) to Color(0xFF3B6644)
    ExpressiveTheme.FOREST_EMERALD -> Color(0xFF156D3F) to Color(0xFF256488)
    ExpressiveTheme.CRIMSON_EMBER -> Color(0xFFB81D38) to Color(0xFF8E4E00)
    ExpressiveTheme.MIDNIGHT_INDIGO -> Color(0xFF283593) to Color(0xFF006780)
    ExpressiveTheme.SOLAR_GOLD -> Color(0xFF8C5D00) to Color(0xFF52643D)
    ExpressiveTheme.SAKURA_ROSE -> Color(0xFFAD2866) to Color(0xFF7E5537)
    ExpressiveTheme.CYBER_LIME -> Color(0xFF4C6700) to Color(0xFF386663)
}

private fun expressivePresetLabel(preset: ExpressiveTheme): Int = when (preset) {
    ExpressiveTheme.DEFAULT -> R.string.theme_preset_default
    ExpressiveTheme.SUNRISE_CORAL -> R.string.theme_preset_sunrise
    ExpressiveTheme.AURORA_VIOLET -> R.string.theme_preset_aurora
    ExpressiveTheme.OCEAN_TEAL -> R.string.theme_preset_ocean
    ExpressiveTheme.FOREST_EMERALD -> R.string.theme_preset_emerald
    ExpressiveTheme.CRIMSON_EMBER -> R.string.theme_preset_crimson
    ExpressiveTheme.MIDNIGHT_INDIGO -> R.string.theme_preset_indigo
    ExpressiveTheme.SOLAR_GOLD -> R.string.theme_preset_solar
    ExpressiveTheme.SAKURA_ROSE -> R.string.theme_preset_sakura
    ExpressiveTheme.CYBER_LIME -> R.string.theme_preset_lime
}

private fun languageLabel(tag: String): Int = when (tag) {
    "en" -> R.string.lang_en
    "es" -> R.string.lang_es
    "fr" -> R.string.lang_fr
    "it" -> R.string.lang_it
    "ru" -> R.string.lang_ru
    "zh" -> R.string.lang_zh
    else -> R.string.lang_system
}

/** Where the alarm is played and how loud it may be when it would play into someone's ears. */
@Composable
fun AudioSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val s = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    SettingsPage(stringResource(R.string.settings_audio_page), onBack, modifier) {
        item {
            SectionTitle(stringResource(R.string.settings_route))
            SettingsGroup {
                item { shape ->
                    ChipChoiceRow(
                        title = stringResource(R.string.settings_route), subtitle = stringResource(R.string.settings_route_hint),
                        options = AudioRoute.entries.toList(), selected = s.audioRoute,
                        onSelect = { r -> viewModel.update { it.copy(audioRoute = r) } },
                        optionLabel = { stringResource(if (it == AudioRoute.PHONE_SPEAKER) R.string.route_speaker else R.string.route_system) }, shape = shape,
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.settings_hearing))
            SettingsGroup {
                item { shape ->
                    SwitchRow(
                        title = stringResource(R.string.settings_hearing_cap), subtitle = stringResource(R.string.settings_hearing_cap_hint),
                        checked = s.hearingSafetyCap, onCheckedChange = { on -> viewModel.update { it.copy(hearingSafetyCap = on) } }, shape = shape,
                    )
                }
                if (s.hearingSafetyCap) {
                    item { shape ->
                        SliderRow(
                            title = stringResource(R.string.settings_hearing_cap_level), valueText = "${s.headphoneCapPercent}%",
                            value = s.headphoneCapPercent.toFloat(), onValueChange = { v -> viewModel.update { it.copy(headphoneCapPercent = (v / 5).roundToInt() * 5) } },
                            valueRange = 20f..100f, steps = 15, shape = shape,
                        )
                    }
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.section_mission_experience))
            SettingsGroup {
                item { shape ->
                    SwitchRow(
                        title = stringResource(R.string.opt_auto_mute_mission),
                        subtitle = stringResource(R.string.opt_auto_mute_mission_hint),
                        checked = s.autoMuteDuringMission,
                        onCheckedChange = { on -> viewModel.update { it.copy(autoMuteDuringMission = on) } },
                        shape = shape,
                    )
                }
                item { shape ->
                    BackupSoundPickerRow(
                        selectedToneId = s.backupToneId,
                        enabled = true,
                        shape = shape,
                        previewer = viewModel.soundPreviewer,
                        onSelect = { id -> viewModel.update { it.copy(backupToneId = id) } },
                    )
                }
            }
        }
    }
}

/** Countdown timers use their own sound so a finished timer is never mistaken for a wake-up alarm. */
@Composable
fun TimerSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val s = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    var pickSound by remember { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_timers), onBack, modifier) {
        item {
            SectionTitle(stringResource(R.string.settings_timers_when_done))
            SettingsGroup {
                item { shape ->
                    ValueRow(title = stringResource(R.string.settings_timer_sound), value = rememberSoundTitle(s.timerSound), shape = shape, onClick = { pickSound = true })
                }
                item { shape ->
                    SwitchRow(
                        title = stringResource(R.string.settings_timer_vibrate), checked = s.timerVibrate,
                        onCheckedChange = { on -> viewModel.update { it.copy(timerVibrate = on) } }, shape = shape,
                    )
                }
            }
        }
    }
    if (pickSound) {
        SoundPickerSheet(
            sound = s.timerSound, onChange = { snd -> viewModel.update { it.copy(timerSound = snd) } },
            onDismiss = { pickSound = false }, previewer = viewModel.soundPreviewer,
        )
    }
}

internal fun themeLabel(m: ThemeMode) = when (m) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.AMOLED -> R.string.theme_amoled
}

internal fun timeFormatLabel(f: TimeFormat) = when (f) {
    TimeFormat.SYSTEM -> R.string.time_format_system
    TimeFormat.H12 -> R.string.time_format_12
    TimeFormat.H24 -> R.string.time_format_24
}

private fun weekStartLabel(w: WeekStart) = when (w) {
    WeekStart.SYSTEM -> R.string.week_system
    WeekStart.MONDAY -> R.string.week_monday
    WeekStart.SATURDAY -> R.string.week_saturday
    WeekStart.SUNDAY -> R.string.week_sunday
}
