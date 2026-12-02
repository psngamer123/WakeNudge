package com.riyadm.wakenudge.ui.edit

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.AlarmWallpaper
import com.riyadm.wakenudge.engine.audio.BundledTones
import com.riyadm.wakenudge.engine.audio.SoundPreviewer
import com.riyadm.wakenudge.ui.ring.wallpaperLabelRes
import com.riyadm.wakenudge.ui.ring.wallpaperPalette
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Interactive Expressive wallpaper gallery + zero-permission Android Photo Picker (`PickVisualMedia`)
 * for choosing an animated alarm background or a custom gallery image.
 */
@Composable
fun AlarmWallpaperPickerRow(
    selected: AlarmWallpaper,
    customPhotoUri: String?,
    enabled: Boolean,
    shape: Shape,
    onSelectWallpaper: (AlarmWallpaper) -> Unit,
    onPickCustomPhoto: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalWakeHaptics.current

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val persisted = withContext(Dispatchers.IO) { persistWallpaperLocally(context, uri) }
            onPickCustomPhoto(persisted ?: uri.toString())
        }
    }

    val presetWallpapers = AlarmWallpaper.entries.filter { it != AlarmWallpaper.CUSTOM_PHOTO }

    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Wallpaper, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.opt_alarm_wallpaper), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.opt_alarm_wallpaper_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(presetWallpapers, key = { it.name }) { preset ->
                    val isSelected = selected == preset
                    val (base, mid, accent) = wallpaperPalette(preset)
                    Surface(
                        onClick = {
                            if (enabled) {
                                haptics.tick()
                                onSelectWallpaper(preset)
                            }
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(18.dp),
                        border = if (isSelected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.width(104.dp).height(76.dp).testTag("wallpaper_preset_${preset.name.lowercase()}"),
                    ) {
                        Box(
                            Modifier
                                .background(Brush.linearGradient(listOf(base, mid, accent)))
                                .padding(8.dp),
                        ) {
                            if (isSelected) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                                }
                            }
                            Text(
                                text = stringResource(wallpaperLabelRes(preset)),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.BottomStart),
                            )
                        }
                    }
                }
                item(key = "custom-photo") {
                    val isCustom = selected == AlarmWallpaper.CUSTOM_PHOTO && !customPhotoUri.isNullOrBlank()
                    Surface(
                        onClick = {
                            if (enabled) {
                                haptics.tick()
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(18.dp),
                        color = if (isCustom) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (isCustom) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.width(114.dp).height(76.dp).testTag("wallpaper_pick_custom_photo"),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Outlined.AddPhotoAlternate,
                                contentDescription = null,
                                tint = if (isCustom) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = stringResource(R.string.wallpaper_custom_photo),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCustom) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Backup alarm sound selector with instant audio preview. Used when backup alarms, escalation layers,
 * or emergency audio fallbacks activate.
 */
@Composable
fun BackupSoundPickerRow(
    selectedToneId: String,
    enabled: Boolean,
    shape: Shape,
    previewer: SoundPreviewer?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalWakeHaptics.current
    val candidates = listOf(BundledTones.BACKUP) + BundledTones.all.filter {
        it.id in setOf("siren", "beacon", "classic", "digital", "radar", "music_brass", "music_synth")
    }

    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.opt_backup_sound), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.opt_backup_sound_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                candidates.forEach { tone ->
                    val isSelected = selectedToneId == tone.id || (selectedToneId.isBlank() && tone.id == BundledTones.BACKUP.id)
                    FilterChip(
                        selected = isSelected,
                        enabled = enabled,
                        onClick = {
                            haptics.tick()
                            onSelect(tone.id)
                            if (tone.id == BundledTones.BACKUP.id) {
                                previewer?.playUri(BundledTones.uri(context, BundledTones.BACKUP).toString(), toggle = false)
                            } else {
                                previewer?.playBundled(tone.id, toggle = false)
                            }
                        },
                        label = { Text(stringResource(tone.nameRes)) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("backup_sound_${tone.id}"),
                    )
                }
            }
        }
    }
}

private fun persistWallpaperLocally(context: Context, uri: Uri): String? = runCatching {
    runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (maxSide > 0 && maxSide / sample > 1440) sample *= 2
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val outFile = File(context.filesDir, "custom_alarm_wallpaper.jpg")
    FileOutputStream(outFile).use { out ->
        decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
    }
    decoded.recycle()
    Uri.fromFile(outFile).toString()
}.getOrNull()
