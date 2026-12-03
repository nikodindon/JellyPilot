package fr.jellypilot.app.feature.downloads

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class DownloadProblem(
    val failure: DownloadFailure,
) : IOException()

internal data class TransferProgress(
    val bytes: Long,
    val total: Long?,
    val etag: String?,
)

/** Originals only. Never forwards an authorization header through a redirect. */
@Suppress("MagicNumber", "ThrowsCount") // HTTP status codes and explicit protocol validation failures.
internal class DownloadTransfer(
    private val client: OkHttpClient =
        OkHttpClient
            .Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .readTimeout(30, TimeUnit.SECONDS)
            .build(),
) {
    suspend fun run(
        url: String,
        headers: Map<String, String>,
        partial: File,
        complete: File,
        etag: String?,
        available: () -> Long,
        progress: suspend (TransferProgress) -> Unit,
    ) = withContext(Dispatchers.IO) {
        coroutineScope {
            val offset = if (etag != null && !etag.startsWith("W/")) partial.length() else 0L
            val request = Request.Builder().url(url).header("Accept-Encoding", "identity")
            headers.forEach { (name, value) -> request.header(name, value) }
            if (offset > 0) request.header("Range", "bytes=$offset-").header("If-Range", requireNotNull(etag))
            val call = client.newCall(request.build())
            val cancellation =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        call.cancel()
                    }
                }
            try {
                call.execute().use { response ->
                    receive(response, offset, etag, partial, complete, available, progress)
                }
            } catch (failure: IOException) {
                currentCoroutineContext().ensureActive()
                throw failure
            } finally {
                cancellation.cancel()
            }
        }
    }

    private suspend fun receive(
        response: okhttp3.Response,
        offset: Long,
        etag: String?,
        partial: File,
        complete: File,
        available: () -> Long,
        progress: suspend (TransferProgress) -> Unit,
    ) {
        validateStatus(response, partial)
        val append = response.code == 206 && offset > 0L
        val start = if (append) offset else 0L
        val rangeTotal = validateRange(response, start, if (append) etag else null, partial)
        val length = response.body.contentLength().takeIf { it >= 0L }
        val total = rangeTotal ?: length?.plus(start)
        if (length != null && length > available() - STORAGE_RESERVE) throw DownloadProblem(DownloadFailure.Storage)
        val validator = response.header("ETag")
        progress(TransferProgress(start, total, validator))
        val written =
            copy(
                response.body.byteStream(),
                partial,
                append,
                TransferProgress(start, total, validator),
                available,
                progress,
            )
        if (written == 0L || total != null && written != total) throw IOException("Incomplete download")
        currentCoroutineContext().ensureActive()
        if (!partial.renameTo(complete)) throw IOException("Cannot finalize download")
        progress(TransferProgress(written, written, validator))
    }

    private fun validateStatus(
        response: okhttp3.Response,
        partial: File,
    ) {
        when (response.code) {
            401, 403 -> throw DownloadProblem(DownloadFailure.Access)
            404 -> throw DownloadProblem(DownloadFailure.Missing)
            416 -> {
                partial.delete()
                throw IOException("Restart download range")
            }
        }
        if (response.code != 200 && response.code != 206) throw DownloadProblem(DownloadFailure.Server)
        val type = response.header("Content-Type").orEmpty()
        if (type.startsWith("text/") ||
            type.startsWith("application/json")
        ) {
            throw DownloadProblem(DownloadFailure.Unsupported)
        }
    }

    private fun validateRange(
        response: okhttp3.Response,
        start: Long,
        etag: String?,
        partial: File,
    ): Long? {
        if (response.code != 206) return null
        val range = parseContentRange(response.header("Content-Range"))
        val validOffset = range?.first == start
        val validValidator = etag == null || response.header("ETag") == etag
        if (!validOffset || !validValidator) {
            partial.delete()
            throw IOException("Invalid download range")
        }
        return range?.second
    }

    private suspend fun copy(
        input: java.io.InputStream,
        partial: File,
        append: Boolean,
        initial: TransferProgress,
        available: () -> Long,
        progress: suspend (TransferProgress) -> Unit,
    ): Long {
        var written = initial.bytes
        java.io.FileOutputStream(partial, append).use { output ->
            val buffer = ByteArray(BUFFER_SIZE)
            var lastUpdate = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (available() < STORAGE_RESERVE + count) throw DownloadProblem(DownloadFailure.Storage)
                output.write(buffer, 0, count)
                written += count
                val now = System.nanoTime()
                if (now - lastUpdate >= UPDATE_INTERVAL_NS) {
                    progress(initial.copy(bytes = written))
                    lastUpdate = now
                }
            }
            output.fd.sync()
        }
        return written
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
        const val STORAGE_RESERVE = 64L * 1024 * 1024
        const val UPDATE_INTERVAL_NS = 500_000_000L
    }
}

@Suppress("MagicNumber") // Regex groups are the three Content-Range fields.
internal fun parseContentRange(value: String?): Pair<Long, Long>? {
    val match = Regex("bytes (\\d+)-(\\d+)/(\\d+)").matchEntire(value.orEmpty()) ?: return null
    val start = match.groupValues[1].toLongOrNull() ?: return null
    val end = match.groupValues[2].toLongOrNull() ?: return null
    val total = match.groupValues[3].toLongOrNull() ?: return null
    return if (start <= end && end < total) start to total else null
}
