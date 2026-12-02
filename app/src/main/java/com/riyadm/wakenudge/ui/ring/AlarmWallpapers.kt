package com.riyadm.wakenudge.ui.ring

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.AlarmWallpaper
import com.riyadm.wakenudge.ui.components.rememberReduceMotion
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Palette preview pair used by wallpaper selector swatches and gradients. */
fun wallpaperPalette(wallpaper: AlarmWallpaper): Triple<Color, Color, Color> = when (wallpaper) {
    AlarmWallpaper.AURORA_PULSE -> Triple(Color(0xFF1A103C), Color(0xFF5B21B6), Color(0xFF06B6D4))
    AlarmWallpaper.SUNRISE_HORIZON -> Triple(Color(0xFF2D1220), Color(0xFFEA580C), Color(0xFFFACC15))
    AlarmWallpaper.DEEP_OCEAN -> Triple(Color(0xFF061A2E), Color(0xFF0284C7), Color(0xFF2DD4BF))
    AlarmWallpaper.NEON_WAVE -> Triple(Color(0xFF140B2D), Color(0xFFEC4899), Color(0xFF6366F1))
    AlarmWallpaper.FOREST_MIST -> Triple(Color(0xFF0A211A), Color(0xFF059669), Color(0xFF84CC16))
    AlarmWallpaper.MIDNIGHT_GOLD -> Triple(Color(0xFF141118), Color(0xFF78350F), Color(0xFFF59E0B))
    AlarmWallpaper.CYBER_GRID -> Triple(Color(0xFF090D1F), Color(0xFF2563EB), Color(0xFFA855F7))
    AlarmWallpaper.CUSTOM_PHOTO -> Triple(Color(0xFF1E1B2E), Color(0xFF4F46E5), Color(0xFF0EA5E9))
}

fun wallpaperLabelRes(wallpaper: AlarmWallpaper): Int = when (wallpaper) {
    AlarmWallpaper.AURORA_PULSE -> R.string.wallpaper_aurora
    AlarmWallpaper.SUNRISE_HORIZON -> R.string.wallpaper_sunrise
    AlarmWallpaper.DEEP_OCEAN -> R.string.wallpaper_ocean
    AlarmWallpaper.NEON_WAVE -> R.string.wallpaper_neon
    AlarmWallpaper.FOREST_MIST -> R.string.wallpaper_forest
    AlarmWallpaper.MIDNIGHT_GOLD -> R.string.wallpaper_gold
    AlarmWallpaper.CYBER_GRID -> R.string.wallpaper_cyber
    AlarmWallpaper.CUSTOM_PHOTO -> R.string.wallpaper_custom_photo
}

/**
 * Full-bleed animated Material 3 Expressive wallpaper backdrop for the ringing screen, snooze cards,
 * and alarm editor preview. Loads user-selected photos off-thread with safe downsampling and applies
 * a high-contrast scrim so clock typography and mission controls remain legible at a glance.
 */
@Composable
fun AlarmWallpaperBackdrop(
    wallpaper: AlarmWallpaper,
    customPhotoUri: String?,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.34f,
) {
    val context = LocalContext.current
    val reduceMotion = rememberReduceMotion()
    val (base, mid, accent) = wallpaperPalette(wallpaper)

    val customBitmap by produceState<ImageBitmap?>(initialValue = null, wallpaper, customPhotoUri) {
        value = if (wallpaper == AlarmWallpaper.CUSTOM_PHOTO && !customPhotoUri.isNullOrBlank()) {
            withContext(Dispatchers.IO) { decodeSampledWallpaper(context, customPhotoUri) }
        } else {
            null
        }
    }

    val phase = if (reduceMotion) {
        0.35f
    } else {
        val infinite = rememberInfiniteTransition(label = "alarmWallpaper")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(tween(11_000, easing = LinearEasing), RepeatMode.Restart),
            label = "wallpaperPhase",
        )
        p
    }
    val breath = if (reduceMotion) {
        0.5f
    } else {
        val infinite = rememberInfiniteTransition(label = "alarmWallpaperBreath")
        val b by infinite.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(tween(5_200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "wallpaperBreath",
        )
        b
    }

    Box(modifier.background(base)) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = (scrimAlpha + 0.14f).coerceIn(0f, 0.85f)),
                                Color.Black.copy(alpha = scrimAlpha.coerceIn(0f, 0.85f)),
                                Color.Black.copy(alpha = (scrimAlpha + 0.26f).coerceIn(0f, 0.9f)),
                            ),
                        ),
                    ),
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(base, mid.copy(alpha = 0.82f), base),
                    ),
                )
                val cx1 = size.width * (0.25f + 0.18f * cos(phase))
                val cy1 = size.height * (0.24f + 0.10f * sin(phase))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.42f + 0.14f * breath), Color.Transparent),
                        center = Offset(cx1, cy1),
                        radius = size.maxDimension * (0.55f + 0.10f * breath),
                    ),
                    center = Offset(cx1, cy1),
                    radius = size.maxDimension * (0.55f + 0.10f * breath),
                )
                val cx2 = size.width * (0.78f - 0.16f * sin(phase * 0.8f))
                val cy2 = size.height * (0.72f + 0.12f * cos(phase * 0.8f))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(mid.copy(alpha = 0.50f), Color.Transparent),
                        center = Offset(cx2, cy2),
                        radius = size.maxDimension * 0.62f,
                    ),
                    center = Offset(cx2, cy2),
                    radius = size.maxDimension * 0.62f,
                )
                if (wallpaper == AlarmWallpaper.CYBER_GRID) {
                    val step = (size.minDimension / 9f).coerceAtLeast(36f)
                    val lineColor = accent.copy(alpha = 0.14f)
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                        x += step
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                        y += step
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha.coerceIn(0f, 0.7f))),
            )
        }
    }
}

private fun decodeSampledWallpaper(context: Context, uriString: String): ImageBitmap? = runCatching {
    val uri = Uri.parse(uriString)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (maxSide > 0 && maxSide / sample > 1280) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
}.getOrNull()
