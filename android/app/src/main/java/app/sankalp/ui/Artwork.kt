package app.sankalp.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Full-screen pictures are immutable nodpi assets. Keep recent scenes across tab changes.
private val pictures = object : LruCache<Int, ImageBitmap>(14 * 1024 * 1024) {
    override fun sizeOf(key: Int, value: ImageBitmap) = value.width * value.height * 4
}

@Composable
internal fun Artwork(
    @DrawableRes art: Int, modifier: Modifier,
    alignment: Alignment = Alignment.Center, contentScale: ContentScale = ContentScale.Crop,
    crossfade: Boolean = false
) {
    val resources = LocalContext.current.resources
    val image by produceState(pictures.get(art), art) {
        value = pictures.get(art) ?: withContext(Dispatchers.Default) {
            BitmapFactory.decodeResource(resources, art).asImageBitmap().also {
                it.prepareToDraw()
                pictures.put(art, it)
            }
        }
    }
    if (crossfade) {
        Crossfade(image, modifier, animationSpec = tween(360), label = "landscape") { ready ->
            ready?.let { Image(it, null, Modifier.fillMaxSize(), alignment, contentScale) }
        }
    } else image?.let { Image(it, null, modifier, alignment, contentScale) }
}
