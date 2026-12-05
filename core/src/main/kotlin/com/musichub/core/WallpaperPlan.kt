package com.musichub.core

import kotlin.math.roundToInt

data class PixelSize(val width: Int, val height: Int) {
    init { require(width > 0 && height > 0) }
    val rgbaBytes: Long get() = width.toLong() * height * 4
}

data class WallpaperPlan(val scaled: PixelSize, val output: PixelSize) {
    init { require(output.width <= scaled.width && output.height <= scaled.height) }
    val left: Int get() = (scaled.width - output.width) / 2
    val top: Int get() = (scaled.height - output.height) / 2
}

/** Center-crop to the window without enlarging the source or retaining invisible pixels. */
fun wallpaperPlan(source: PixelSize, window: PixelSize): WallpaperPlan {
    val factor = minOf(1.0, source.width.toDouble() / window.width,
        source.height.toDouble() / window.height, 4096.0 / maxOf(window.width, window.height))
    val output = PixelSize(
        (window.width * factor).roundToInt().coerceIn(1, source.width),
        (window.height * factor).roundToInt().coerceIn(1, source.height))
    val scale = maxOf(output.width.toDouble() / source.width, output.height.toDouble() / source.height)
    val scaled = PixelSize(
        (source.width * scale).roundToInt().coerceIn(output.width, source.width),
        (source.height * scale).roundToInt().coerceIn(output.height, source.height))
    return WallpaperPlan(scaled, output)
}

/** BitmapFactory accepts powers of two; never subsample below the required cover resolution. */
fun wallpaperSampleSize(source: PixelSize, target: PixelSize): Int {
    require(target.width <= source.width && target.height <= source.height)
    var sample = 1
    while (source.width / sample / 2 >= target.width && source.height / sample / 2 >= target.height)
        sample *= 2
    return sample
}
