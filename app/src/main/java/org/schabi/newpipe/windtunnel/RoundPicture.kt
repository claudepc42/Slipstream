package org.schabi.newpipe.windtunnel

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import org.schabi.newpipe.util.image.ImageStrategy

/**
 * The preview picture of a video, without the black bars around it, filling the given space.
 *
 * @param urls addresses to try, best first; previews in high resolution do not always exist
 * @param trim whether to cut off black bars
 * @param missing shown instead when there is no picture
 */
@Composable
fun VideoPicture(
    urls: List<String>,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    trim: Boolean = true,
    missing: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    var attempt by remember(urls) { mutableIntStateOf(0) }
    if (attempt >= urls.size || !ImageStrategy.shouldLoadImages()) {
        missing()
        return
    }
    val request = remember(urls, attempt, trim) {
        val request = ImageRequest.Builder(context).data(urls[attempt]).size(Size.ORIGINAL)
        if (trim) request.transformations(TrimBars)
        request.build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        modifier = modifier,
        onError = { attempt++ },
        contentScale = contentScale
    )
}

/** Cuts off the black bars that YouTube adds to 4:3 previews, and those that films bring along. */
private object TrimBars : Transformation() {
    /** The widest films in a 4:3 preview leave 22% above and below. */
    private const val MOST = 0.23f
    private const val DARK = 30

    override val cacheKey = "trim-bars"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val row = IntArray(input.width)
        fun isDark(y: Int): Boolean {
            input.getPixels(row, 0, row.size, 0, y, row.size, 1)
            for (x in row.indices step 3) {
                val pixel = row[x]
                if ((pixel shr 16 and 0xff) > DARK || (pixel shr 8 and 0xff) > DARK || (pixel and 0xff) > DARK) return false
            }
            return true
        }

        // bars come in pairs; a dark sky on its own stays
        val most = (input.height * MOST).toInt()
        var bar = 0
        while (bar < most && isDark(bar) && isDark(input.height - 1 - bar)) bar++
        if (bar < input.height / 50) return input
        val cut = bar + (input.height / 120).coerceAtLeast(2)
        return Bitmap.createBitmap(input, 0, cut, input.width, input.height - 2 * cut)
    }
}
