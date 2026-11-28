package fr.jellypilot.app.core.datastore

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SearchHistoryTest {
    @Test
    fun `deduplicates case insensitively and moves a search to the front`() {
        assertEquals(listOf("Album", "Film"), SearchHistory.remember(listOf("Film", "album"), " Album "))
    }

    @Test
    fun `ignores blank input and bounds stored history`() {
        assertEquals(listOf("Film"), SearchHistory.remember(listOf("Film"), " "))
        val history = SearchHistory.remember((1..15).map(Int::toString), "new")
        assertEquals(10, history.size)
        assertEquals("new", history.first())
        assertEquals(120, SearchHistory.remember(emptyList(), "a".repeat(150)).first().length)
    }
}
