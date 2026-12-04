package com.scrollrevise.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

/**
 * Shows a card's picture. Animated GIF/WebP loop on Android 9+; older phones show the first frame.
 * [source] is "asset:path/in/assets" (built-in packs) or "file:/absolute/path" (imported packs).
 * If it can't be loaded, nothing is shown.
 */
@Composable
fun AnimatedImage(source: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val drawable by produceState<Drawable?>(null, source) {
        value = withContext(Dispatchers.IO) { runCatching { load(context, source) }.getOrNull() }
    }
    val d = drawable ?: return

    DisposableEffect(d) {
        (d as? Animatable)?.start()
        onDispose { (d as? Animatable)?.stop() }
    }
    val ratio = if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) d.intrinsicWidth.toFloat() / d.intrinsicHeight else 1.6f
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
        update = { view ->
            if (view.drawable !== d) view.setImageDrawable(d)
            (d as? Animatable)?.start()
        },
        modifier = modifier.aspectRatio(ratio),
    )
}

private fun load(context: Context, source: String): Drawable? {
    val asset = source.removePrefix("asset:").takeIf { source.startsWith("asset:") }
    val file = source.removePrefix("file:").takeIf { source.startsWith("file:") }?.let(::File)
    if (asset == null && file == null) return null

    if (Build.VERSION.SDK_INT >= 28) {
        val src = if (asset != null) ImageDecoder.createSource(context.assets, asset) else ImageDecoder.createSource(file!!)
        return ImageDecoder.decodeDrawable(src)
    }
    val stream = if (asset != null) context.assets.open(asset) else FileInputStream(file!!)
    val bitmap = stream.use(BitmapFactory::decodeStream) ?: return null
    return BitmapDrawable(context.resources, bitmap)
}
