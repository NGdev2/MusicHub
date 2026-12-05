package com.musichub.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.musichub.R
import com.musichub.core.PixelSize
import com.musichub.core.wallpaperPlan
import com.musichub.core.wallpaperSampleSize
import com.musichub.musicHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.roundToInt

private val wallpaperDispatcher = Dispatchers.IO.limitedParallelism(1)

@Composable
internal fun HubWallpaper(modifier: Modifier) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val viewport = remember(context, configuration.screenWidthDp, configuration.screenHeightDp,
        configuration.densityDpi) {
        wallpaperViewport(context, configuration)
    }
    val resources = context.resources
    val image by produceState<ImageBitmap?>(null, resources, viewport) {
        value = withContext(wallpaperDispatcher) {
            try {
                val bitmap = decodeWallpaper(resources, viewport)
                context.musicHub.diagnostics.log("wallpaper.decoded", mapOf(
                    "windowWidth" to viewport.width.toLong(), "windowHeight" to viewport.height.toLong(),
                    "width" to bitmap.width.toLong(), "height" to bitmap.height.toLong(),
                    "pixelBytes" to bitmap.byteCount.toLong()))
                bitmap.asImageBitmap()
            } catch (error: Exception) {
                ensureActive()
                context.musicHub.diagnostics.log("wallpaper.decode.failed", error = error)
                null
            }
        }
    }
    image?.let {
        Image(bitmap = it, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    }
}

private fun wallpaperViewport(context: Context, configuration: Configuration): PixelSize {
    // Window bounds do not shrink with the keyboard; avoid redecoding while typing a search.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
        if (bounds != null && bounds.width() > 0 && bounds.height() > 0)
            return PixelSize(bounds.width(), bounds.height())
    }
    val metrics = context.resources.displayMetrics
    val width = (configuration.screenWidthDp * metrics.density).roundToInt()
    val height = (configuration.screenHeightDp * metrics.density).roundToInt()
    return PixelSize(width.takeIf { it > 0 } ?: metrics.widthPixels.coerceAtLeast(1),
        height.takeIf { it > 0 } ?: metrics.heightPixels.coerceAtLeast(1))
}

internal fun decodeWallpaper(resources: Resources, viewport: PixelSize): Bitmap =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decodeModernWallpaper(resources, viewport)
    else decodeLegacyWallpaper(resources, viewport)

@RequiresApi(28)
private fun decodeModernWallpaper(resources: Resources, viewport: PixelSize): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resources, R.drawable.hub_background)) { decoder, info, _ ->
        val plan = wallpaperPlan(PixelSize(info.size.width, info.size.height), viewport)
        decoder.setTargetSize(plan.scaled.width, plan.scaled.height)
        if (plan.scaled != plan.output) {
            decoder.setCrop(Rect(plan.left, plan.top,
                plan.left + plan.output.width, plan.top + plan.output.height))
        }
    }

internal fun decodeLegacyWallpaper(resources: Resources, viewport: PixelSize): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
    BitmapFactory.decodeResource(resources, R.drawable.hub_background, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Invalid wallpaper dimensions")
    val source = PixelSize(bounds.outWidth, bounds.outHeight)
    val plan = wallpaperPlan(source, viewport)
    val sampled = BitmapFactory.decodeResource(resources, R.drawable.hub_background,
        BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = wallpaperSampleSize(source, plan.scaled)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: throw IOException("Cannot decode wallpaper")
    if (plan.output == plan.scaled && sampled.width == plan.output.width && sampled.height == plan.output.height)
        return sampled
    try {
        val output = Bitmap.createBitmap(plan.output.width, plan.output.height, Bitmap.Config.ARGB_8888)
        Canvas(output).drawBitmap(sampled, null, RectF(
            -plan.left.toFloat(), -plan.top.toFloat(),
            (plan.scaled.width - plan.left).toFloat(), (plan.scaled.height - plan.top).toFloat()),
            Paint(Paint.FILTER_BITMAP_FLAG))
        return output
    } finally {
        sampled.recycle()
    }
}
