package dev.shinyaigeek.openui.glance.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.text.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pictures for a widget. The launcher cannot fetch a URL: a RemoteViews image is a bitmap this
 * process decoded, and all bitmaps of one update share a budget of 1.5 screens of pixels. So an
 * image is fetched here, decoded no larger than [MaxSide], and drawn once it is in memory.
 */
internal object Images {
    const val MaxSide = 480
    private val cache = LruCache<String, Bitmap>(12)

    suspend fun load(src: String): Bitmap? = cache.get(src) ?: withContext(Dispatchers.IO) {
        runCatching {
            val bytes = when {
                src.startsWith("data:") -> Base64.decode(src.substringAfter(","), Base64.DEFAULT)
                src.startsWith("https://") || src.startsWith("http://") ->
                    (URL(src).openConnection() as HttpURLConnection).run {
                        connectTimeout = 8000
                        readTimeout = 8000
                        try { inputStream.use { it.readBytes() } } finally { disconnect() }
                    }
                else -> return@runCatching null
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MaxSide) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()?.also { cache.put(src, it) }
    }
}

@Composable
internal fun RemoteImage(src: String?, alt: String?, height: Dp, modifier: GlanceModifier = GlanceModifier.fillMaxWidth()) {
    val bitmap by produceState<Bitmap?>(null, src) { value = src?.let { Images.load(it) } }
    val loaded = bitmap
    if (loaded != null) Image(ImageProvider(loaded), alt, modifier.height(height).cornerRadius(12.dp), ContentScale.Crop)
    else Box(modifier.panel("sunk", 8.dp)) { Text(alt ?: "", style = muted()) }
}
