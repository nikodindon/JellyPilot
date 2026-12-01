package fr.jellypilot.app.core.designsystem.component

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap

private const val COLOR_SAMPLE_SIZE = 24
private const val ARTWORK_SIZE = 640

/** Shared decorative artwork with an intentional placeholder, including failed image requests. */
@Composable
fun CoverArtwork(
    url: String?,
    modifier: Modifier = Modifier,
    music: Boolean = true,
    onTint: ((Color) -> Unit)? = null,
) {
    val context = LocalContext.current
    val model =
        remember(url, context, onTint != null) {
            if (onTint ==
                null
            ) {
                url
            } else {
                ImageRequest
                    .Builder(context)
                    .data(url)
                    .size(ARTWORK_SIZE)
                    .allowHardware(false)
                    .build()
            }
        }
    Box(
        modifier.background(
            Brush.linearGradient(
                listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainerHigh),
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (music) Icons.Rounded.Album else Icons.Rounded.Movie,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(40.dp),
        )
        AsyncImage(
            model = model,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            onSuccess = { success ->
                if (onTint != null) {
                    runCatching {
                        val bitmap =
                            success.result.image.toBitmap(
                                COLOR_SAMPLE_SIZE,
                                COLOR_SAMPLE_SIZE,
                                Bitmap.Config.ARGB_8888,
                            )
                        var red = 0L
                        var green = 0L
                        var blue = 0L
                        for (y in 0 until bitmap.height) {
                            for (x in 0 until bitmap.width) {
                                val pixel = bitmap.getPixel(x, y)
                                red += android.graphics.Color.red(pixel)
                                green += android.graphics.Color.green(pixel)
                                blue += android.graphics.Color.blue(pixel)
                            }
                        }
                        val pixels = bitmap.width * bitmap.height
                        Color(
                            android.graphics.Color.rgb(
                                (red / pixels).toInt(),
                                (green / pixels).toInt(),
                                (
                                    blue /
                                        pixels
                                ).toInt(),
                            ),
                        )
                    }.onSuccess(onTint)
                }
            },
        )
    }
}
