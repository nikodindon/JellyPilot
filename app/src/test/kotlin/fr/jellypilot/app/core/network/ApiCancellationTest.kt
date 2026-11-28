package fr.jellypilot.app.core.network

import kotlinx.coroutines.CancellationException
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ApiCancellationTest {
    @Test
    fun `does not turn cancelled requests into generic errors`() {
        assertThrows(CancellationException::class.java) {
            runCatchingApi<Unit> { throw CancellationException("cancelled") }
        }
    }
}
