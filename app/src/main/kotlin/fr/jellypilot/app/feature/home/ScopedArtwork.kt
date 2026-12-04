package fr.jellypilot.app.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import fr.jellypilot.app.core.network.IMAGE_SERVER
import fr.jellypilot.app.core.network.IMAGE_USER
import fr.jellypilot.app.core.network.IMAGE_USERNAME
import fr.jellypilot.app.domain.model.SearchAccount
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Tokens are deliberately absent from the model, markers and cache identity. */
@Composable
internal fun scopedArtwork(
    url: String?,
    account: SearchAccount,
): ImageRequest? {
    if (url == null) return null
    val context = LocalContext.current
    return remember(context, url, account.key, account.userName) {
        fun encode(value: String) = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
        val headers =
            NetworkHeaders
                .Builder()
                .set(IMAGE_SERVER, encode(account.serverUrl))
                .set(IMAGE_USER, encode(account.userId))
                .set(IMAGE_USERNAME, encode(account.userName))
                .build()
        ImageRequest
            .Builder(context)
            .data(url)
            .httpHeaders(headers)
            .memoryCacheKey("${account.key}|$url")
            .diskCacheKey("${account.key}|$url")
            .build()
    }
}
