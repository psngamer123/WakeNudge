@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.riyadm.wakenudge.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.MissionType
import com.riyadm.wakenudge.missions.MissionInfo

/**
 * Expressive 3 Quick Alarms & Nap Studio card: one-tap Power Nap (20m), Full Sleep Cycle (90m),
 * rapid +5m..+60m shortcuts, custom timer with optional wake mission, plus quick entries to Mission Lab & Smart Bulb.
 */
@Composable
internal fun QuickAlarmsCard(
    onQuickAlarm: (minutes: Int, customLabel: String?, missionType: MissionType?) -> Unit,
    onOpenMissionLab: () -> Unit,
    onOpenSmartBulb: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCustom by remember { mutableStateOf(false) }
    var customInput by remember { mutableStateOf("20") }
    var selectedMission by remember { mutableStateOf<MissionType?>(null) }
    val presets = remember { listOf(5, 10, 15, 30, 45, 60) }
    val quickMissions = remember {
        listOf<MissionType?>(
            null,
            MissionType.MATH,
            MissionType.WORD_SCRAMBLE,
            MissionType.ODD_ONE_OUT,
            MissionType.EQUATION_TRUE_FALSE,
            MissionType.BALANCE_HOLD,
            MissionType.STROOP_COLOR,
            MissionType.SEQUENCE_SORT,
            MissionType.RHYTHM,
            MissionType.REACTION,
            MissionType.BREATHE,
        )
    }

    val powerNapLabel = stringResource(R.string.quick_alarms_power_nap_label)
    val fullCycleLabel = stringResource(R.string.quick_alarms_full_cycle_label)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().testTag("quick_alarms_card"),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Icon(Icons.Outlined.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.quick_alarms_title),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(
                        onClick = onOpenMissionLab,
                        label = { Text(stringResource(R.string.mission_lab_open), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("alarms_mission_lab_chip"),
                    )
                    AssistChip(
                        onClick = onOpenSmartBulb,
                        label = { Text(stringResource(R.string.morning_opt_smart_bulb), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("alarms_smart_bulb_chip"),
                    )
                }
            }

            // Featured Nap Presets
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { onQuickAlarm(20, powerNapLabel, null) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.weight(1f).testTag("quick_alarm_power_nap"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.SelfImprovement, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
                        Column {
                            Text(stringResource(R.string.quick_alarms_power_nap), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("20 min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                        }
                    }
                }
                Surface(
                    onClick = { onQuickAlarm(90, fullCycleLabel, null) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.weight(1f).testTag("quick_alarm_full_cycle"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.Hotel, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
                        Column {
                            Text(stringResource(R.string.quick_alarms_full_cycle), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
                            Text("90 min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f))
                        }
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(presets, key = { it }) { mins ->
                    AssistChip(
                        onClick = { onQuickAlarm(mins, null, null) },
                        label = { Text(stringResource(R.string.quick_alarms_minutes_chip, mins)) },
                        modifier = Modifier.testTag("quick_alarm_$mins"),
                    )
                }
                item(key = "custom") {
                    AssistChip(
                        onClick = { showCustom = true },
                        label = { Text(stringResource(R.string.quick_alarms_custom)) },
                        modifier = Modifier.testTag("quick_alarm_custom"),
                    )
                }
            }
        }
    }

    if (showCustom) {
        val parsed = customInput.trim().toIntOrNull()?.takeIf { it in 1..720 }
        AlertDialog(
            onDismissRequest = { showCustom = false },
            title = { Text(stringResource(R.string.quick_alarms_custom_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { s -> customInput = s.filter { it.isDigit() }.take(3) },
                        label = { Text(stringResource(R.string.quick_alarms_minutes_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("quick_alarm_custom_input"),
                    )
                    Text(
                        text = stringResource(R.string.quick_alarms_mission_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickMissions, key = { it?.name ?: "NONE" }) { mt ->
                            FilterChip(
                                selected = selectedMission == mt,
                                onClick = { selectedMission = mt },
                                label = {
                                    Text(
                                        if (mt == null) stringResource(R.string.edit_mission_none)
                                        else stringResource(MissionInfo.titleRes(mt)),
                                    )
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        parsed?.let { onQuickAlarm(it, null, selectedMission) }
                        showCustom = false
                    },
                    enabled = parsed != null,
                    modifier = Modifier.testTag("quick_alarm_custom_confirm"),
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showCustom = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
