package fr.jellypilot.app.core.network

import fr.jellypilot.app.BuildConfig
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Builds image URLs for Jellyfin items, persons and users (auth header is added by the Coil client). */
object ImageUrls {
    fun item(
        serverUrl: String,
        itemId: String,
        type: String,
        tag: String?,
        maxWidth: Int,
    ): String? {
        if (tag.isNullOrBlank()) return null
        val base = runCatching { serverUrl.toHttpUrl() }.getOrNull() ?: return null
        return base
            .newBuilder()
            .addPathSegment("Items")
            .addPathSegment(itemId)
            .addPathSegment("Images")
            .addPathSegment(type)
            .addQueryParameter("maxWidth", maxWidth.toString())
            .addQueryParameter("tag", tag)
            .addQueryParameter("quality", "90")
            .build()
            .toString()
    }

    fun person(
        serverUrl: String,
        personId: String,
        tag: String?,
        maxWidth: Int = 240,
    ): String? {
        if (tag.isNullOrBlank()) return null
        val base = runCatching { serverUrl.toHttpUrl() }.getOrNull() ?: return null
        return base
            .newBuilder()
            .addPathSegment("Items")
            .addPathSegment(personId)
            .addPathSegment("Images")
            .addPathSegment("Primary")
            .addQueryParameter("maxWidth", maxWidth.toString())
            .addQueryParameter("tag", tag)
            .build()
            .toString()
    }

    /** MediaBrowser Authorization header value (same format as the Jellyfin clients). */
    fun authHeader(
        token: String,
        deviceId: String,
        deviceName: String,
    ): String {
        val safeDevice = deviceName.replace("\"", "")
        return "MediaBrowser Client=\"${JellyfinClient.CLIENT_NAME}\", Device=\"$safeDevice\", " +
            "DeviceId=\"$deviceId\", Version=\"${BuildConfig.VERSION_NAME}\", Token=\"$token\""
    }

    /** True when [url] points at the given Jellyfin server (host + port). */
    fun belongsToServer(
        url: String,
        serverUrl: String,
    ): Boolean {
        val target = runCatching { url.toHttpUrl() }.getOrNull() ?: return false
        val base: HttpUrl = runCatching { serverUrl.toHttpUrl() }.getOrNull() ?: return false
        val prefix = base.encodedPath.trimEnd('/')
        val underBase = target.encodedPath == prefix || target.encodedPath.startsWith("$prefix/")
        val sameOrigin = target.scheme == base.scheme && target.host == base.host && target.port == base.port
        return sameOrigin && underBase
    }
}
