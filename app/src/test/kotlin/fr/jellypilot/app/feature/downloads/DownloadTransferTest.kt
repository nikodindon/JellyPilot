package fr.jellypilot.app.feature.downloads

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class DownloadTransferTest {
    @TempDir lateinit var directory: File

    private val partial get() = File(directory, "test.part")
    private val complete get() = File(directory, "test.media")
    private val headers = mapOf("Authorization" to "fake-download-token")

    @Test
    fun `original becomes available only after complete transfer`() =
        runBlocking {
            val server = MockWebServer()
            server.enqueue(MockResponse().setBody("abcdef").setHeader("ETag", "\"v1\""))
            server.start()
            try {
                DownloadTransfer().run(
                    server
                        .url(
                            "/Items/test/Download",
                        ).toString(),
                    headers,
                    partial,
                    complete,
                    null,
                    {
                        Long.MAX_VALUE
                    },
                ) {}
                assertEquals("abcdef", complete.readText())
                assertFalse(partial.exists())
                val request = server.takeRequest()
                assertEquals("fake-download-token", request.getHeader("Authorization"))
                assertFalse(request.requestUrl.toString().contains("fake-download-token"))
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `strong etag and matching range resume without truncating prior bytes`() =
        runBlocking {
            partial.writeText("abc")
            val server = MockWebServer()
            server.enqueue(
                MockResponse()
                    .setResponseCode(
                        206,
                    ).setBody("def")
                    .setHeader("Content-Range", "bytes 3-5/6")
                    .setHeader("ETag", "\"v1\""),
            )
            server.start()
            try {
                DownloadTransfer().run(
                    server.url("/").toString(),
                    headers,
                    partial,
                    complete,
                    "\"v1\"",
                    { Long.MAX_VALUE },
                ) {}
                assertEquals("abcdef", complete.readText())
                val request = server.takeRequest()
                assertEquals("bytes=3-", request.getHeader("Range"))
                assertEquals("\"v1\"", request.getHeader("If-Range"))
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `a changed file returned as 200 replaces the part rather than appending`() =
        runBlocking {
            partial.writeText("old")
            val server = MockWebServer()
            server.enqueue(MockResponse().setBody("newfile").setHeader("ETag", "\"v2\""))
            server.start()
            try {
                DownloadTransfer().run(
                    server.url("/").toString(),
                    headers,
                    partial,
                    complete,
                    "\"v1\"",
                    { Long.MAX_VALUE },
                ) {}
                assertEquals("newfile", complete.readText())
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `invalid range is rejected and cannot create a playable file`() =
        runBlocking {
            partial.writeText("abc")
            val server = MockWebServer()
            server.enqueue(
                MockResponse()
                    .setResponseCode(
                        206,
                    ).setBody("def")
                    .setHeader("Content-Range", "bytes 0-2/6")
                    .setHeader("ETag", "\"v1\""),
            )
            server.start()
            try {
                var failed = false
                try {
                    DownloadTransfer().run(
                        server.url("/").toString(),
                        headers,
                        partial,
                        complete,
                        "\"v1\"",
                        { Long.MAX_VALUE },
                    ) {}
                } catch (
                    _: IOException,
                ) {
                    failed = true
                }
                assertTrue(failed)
                assertFalse(complete.exists())
                assertFalse(partial.exists())
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `redirect never receives the authentication header`() =
        runBlocking {
            val origin = MockWebServer()
            val other = MockWebServer()
            other.start()
            origin.enqueue(MockResponse().setResponseCode(302).setHeader("Location", other.url("/private")))
            origin.start()
            try {
                var failed = false
                try {
                    DownloadTransfer().run(
                        origin.url("/").toString(),
                        headers,
                        partial,
                        complete,
                        null,
                        { Long.MAX_VALUE },
                    ) {}
                } catch (
                    _: DownloadProblem,
                ) {
                    failed = true
                }
                assertTrue(failed)
                assertNull(other.takeRequest(100, TimeUnit.MILLISECONDS))
                assertFalse(complete.exists())
            } finally {
                origin.shutdown()
                other.shutdown()
            }
        }

    @Test
    fun `insufficient storage fails before exposing media`() =
        runBlocking {
            val server = MockWebServer()
            server.enqueue(MockResponse().setBody("abcdef"))
            server.start()
            try {
                var reason: DownloadFailure? = null
                try {
                    DownloadTransfer().run(server.url("/").toString(), headers, partial, complete, null, { 0L }) {}
                } catch (
                    failure: DownloadProblem,
                ) {
                    reason = failure.failure
                }
                assertEquals(DownloadFailure.Storage, reason)
                assertFalse(complete.exists())
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `cancellation closes network IO and never finalizes partial bytes`() =
        runBlocking {
            val server = MockWebServer()
            server.enqueue(MockResponse().setBody("a".repeat(1024 * 100)).throttleBody(1024, 1, TimeUnit.SECONDS))
            server.start()
            try {
                val started = CompletableDeferred<Unit>()
                val job =
                    launch {
                        DownloadTransfer().run(
                            server.url("/").toString(),
                            headers,
                            partial,
                            complete,
                            null,
                            { Long.MAX_VALUE },
                        ) {
                            if (it.bytes > 0) started.complete(Unit)
                        }
                    }
                withTimeout(5000) {
                    started.await()
                    job.cancelAndJoin()
                }
                assertFalse(complete.exists())
                assertTrue(partial.isFile)
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `content range parser rejects impossible offsets and unknown totals`() {
        assertEquals(3L to 6L, parseContentRange("bytes 3-5/6"))
        assertNull(parseContentRange("bytes 3-6/6"))
        assertNull(parseContentRange("bytes 5-3/6"))
        assertNull(parseContentRange("bytes 0-5/*"))
    }
}
