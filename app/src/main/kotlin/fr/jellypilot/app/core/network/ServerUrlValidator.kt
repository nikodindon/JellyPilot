package fr.jellypilot.app.core.network

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

private const val BYTE_MASK = 0xFF
private const val CGNAT_FIRST_OCTET = 100
private const val CGNAT_SECOND_OCTET_MIN = 64
private const val CGNAT_SECOND_OCTET_MAX = 127
private const val IPV6_ULA_MASK = 0xFE
private const val IPV6_ULA_PREFIX = 0xFC

/** A normalized, validated Jellyfin server base URL (no trailing slash). */
data class ServerAddress(
    val url: String,
) {
    val isCleartext: Boolean get() = url.startsWith("http://")
    val host: String get() = url.toHttpUrlOrNull()?.host.orEmpty()
}

/**
 * Normalizes and validates user-entered server URLs.
 *
 * Security rule: plain HTTP is accepted only for private addresses (RFC 1918, loopback,
 * IPv6 ULA/link-local), CGNAT/Tailscale 100.64/10, `*.local` and single-label LAN hostnames.
 * Public hosts must use HTTPS. This complements the Android network security config.
 */
object ServerUrlValidator {
    fun validate(rawInput: String): AppResult<ServerAddress> {
        val input = rawInput.trim()
        if (input.isEmpty()) return AppResult.Failure(AppError.InvalidUrl)

        val withScheme =
            when {
                input.startsWith("http://", ignoreCase = true) -> input
                input.startsWith("https://", ignoreCase = true) -> input
                input.contains("://") -> return AppResult.Failure(AppError.InvalidUrl)
                else -> "http://$input"
            }
        val parsed = withScheme.toHttpUrlOrNull() ?: return AppResult.Failure(AppError.InvalidUrl)
        if (parsed.host.isBlank()) return AppResult.Failure(AppError.InvalidUrl)
        if (parsed.query != null || parsed.fragment != null) return AppResult.Failure(AppError.InvalidUrl)

        val normalized = normalize(parsed)

        if (parsed.scheme == "http" && !isPrivateHost(parsed.host)) {
            return AppResult.Failure(AppError.NotPrivateAddress)
        }
        return AppResult.Success(ServerAddress(normalized))
    }

    /**
     * Adds the Jellyfin default port (8096) when the user typed a bare LAN address without
     * port or path, and strips trailing slashes so path segments can be appended safely.
     */
    private fun normalize(url: HttpUrl): String {
        val hasExplicitPort = url.port != HttpUrl.defaultPort(url.scheme)
        val isBareAddress = !hasExplicitPort && url.encodedPath == "/"
        val effective =
            if (url.scheme == "http" && isBareAddress) {
                url.newBuilder().port(DEFAULT_HTTP_PORT).build()
            } else {
                url
            }
        val builder =
            effective
                .newBuilder()
                .query(null)
                .fragment(null)
        var result = builder.build().toString()
        while (result.endsWith("/")) result = result.dropLast(1)
        return result
    }

    fun isPrivateHost(host: String): Boolean {
        val normalizedHost = host.lowercase()
        if (normalizedHost == "localhost" || normalizedHost.endsWith(".localhost")) return true
        if (normalizedHost.endsWith(".local")) return true
        if (normalizedHost.endsWith(".ts.net")) return true
        if (!normalizedHost.contains('.') && !normalizedHost.contains(':')) return true
        val address =
            runCatching { InetAddress.getByName(normalizedHost) }.getOrNull()
                ?: return false
        return address.isLoopbackAddress ||
            address.isSiteLocalAddress ||
            address.isLinkLocalAddress ||
            address.isAnyLocalAddress ||
            (address is Inet4Address && isCgnat(address)) ||
            (address is Inet6Address && isUniqueLocal(address))
    }

    private fun isCgnat(address: Inet4Address): Boolean {
        val bytes = address.address
        val first = bytes[0].toInt() and BYTE_MASK
        val second = bytes[1].toInt() and BYTE_MASK
        return first == CGNAT_FIRST_OCTET && second in CGNAT_SECOND_OCTET_MIN..CGNAT_SECOND_OCTET_MAX
    }

    private fun isUniqueLocal(address: Inet6Address): Boolean {
        val first = address.address[0].toInt() and IPV6_ULA_MASK
        return first == IPV6_ULA_PREFIX
    }

    const val DEFAULT_HTTP_PORT = 8096
}
