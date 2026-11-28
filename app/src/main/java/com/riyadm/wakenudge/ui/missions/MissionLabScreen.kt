package com.riyadm.wakenudge.ui.missions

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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.domain.model.MissionType
import com.riyadm.wakenudge.missions.MissionInfo
import com.riyadm.wakenudge.missions.MissionPreview
import com.riyadm.wakenudge.missions.MissionSetup
import com.riyadm.wakenudge.ui.theme.Blobs
import com.riyadm.wakenudge.ui.theme.PolygonShape

private enum class LabCategory(val labelRes: Int) {
    ALL(R.string.mission_cat_all),
    BRAIN(R.string.mission_cat_brain),
    BODY(R.string.mission_cat_body),
    CAMERA(R.string.mission_cat_camera),
}

private fun MissionType.labCategory(): LabCategory = when (this) {
    MissionType.SHAKE, MissionType.STEPS, MissionType.SQUATS -> LabCategory.BODY
    MissionType.QR_BARCODE, MissionType.NFC, MissionType.PHOTO -> LabCategory.CAMERA
    else -> LabCategory.BRAIN
}

/**
 * Interactive Mission Lab allowing users to select difficulty, browse by category, and practice any mission
 * immediately without waiting for an alarm to ring.
 */
@Composable
fun MissionLabScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var category by remember { mutableStateOf(LabCategory.ALL) }
    var difficulty by remember { mutableStateOf(Difficulty.MEDIUM) }
    var setupConfig by remember { mutableStateOf<MissionConfig?>(null) }
    var previewConfig by remember { mutableStateOf<MissionConfig?>(null) }

    val missions = remember(category) {
        MissionInfo.pickerOrder.filter { category == LabCategory.ALL || it.labCategory() == category }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mission_lab_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("mission_lab_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "subtitle") {
                Text(
                    text = stringResource(R.string.mission_lab_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            item(key = "difficulty") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Difficulty.entries, key = { it.name }) { diff ->
                        FilterChip(
                            selected = difficulty == diff,
                            onClick = { difficulty = diff },
                            label = {
                                Text(
                                    stringResource(
                                        when (diff) {
                                            Difficulty.EASY -> R.string.difficulty_easy
                                            Difficulty.MEDIUM -> R.string.difficulty_medium
                                            Difficulty.HARD -> R.string.difficulty_hard
                                        },
                                    ),
                                )
                            },
                            modifier = Modifier.testTag("lab_diff_${diff.name.lowercase()}"),
                        )
                    }
                }
            }
            item(key = "categories") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LabCategory.entries, key = { it.name }) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(stringResource(cat.labelRes)) },
                            modifier = Modifier.testTag("lab_cat_${cat.name.lowercase()}"),
                        )
                    }
                }
            }
            items(missions, key = { it.name }) { type ->
                val supported = MissionInfo.isSupported(context, type)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().animateItem(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(PolygonShape(Blobs.Cookie))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                MissionInfo.icon(type),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(
                                text = stringResource(MissionInfo.titleRes(type)),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (supported) 1f else 0.5f),
                            )
                            Text(
                                text = stringResource(if (supported) MissionInfo.descriptionRes(type) else MissionInfo.unsupportedReasonRes(type)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val cfg = MissionConfig(type = type, difficulty = difficulty)
                                if (type.needsSetup) {
                                    setupConfig = cfg
                                } else {
                                    previewConfig = cfg
                                }
                            },
                            enabled = supported,
                            modifier = Modifier.testTag("lab_try_${type.name.lowercase()}"),
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(stringResource(R.string.mission_lab_try))
                        }
                    }
                }
            }
        }
    }

    setupConfig?.let { cfg ->
        LabDialog(onDismiss = { setupConfig = null }) {
            MissionSetup(
                config = cfg,
                onSaved = { configured ->
                    setupConfig = null
                    previewConfig = configured
                },
                onCancel = { setupConfig = null },
            )
        }
    }

    previewConfig?.let { cfg ->
        LabDialog(onDismiss = { previewConfig = null }) {
            MissionPreview(config = cfg, onClose = { previewConfig = null })
        }
    }
}

@Composable
private fun LabDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
        }
    }
}
