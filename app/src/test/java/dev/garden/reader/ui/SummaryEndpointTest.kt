package dev.garden.reader.ui

import org.junit.Test
import org.junit.Assert.*

class SummaryEndpointTest {
    @Test fun acceptsCustomPath() {
        assertEquals("/v1/chat/completions", summaryEndpoint("https://example.org/v1/chat/completions").path)
    }
    @Test fun rejectsInsecureOrEmbeddedCredentials() {
        listOf("http://example.org", "https://key@example.org", "https://example.org/?key=value", "https:///path")
            .forEach { assertTrue(runCatching { summaryEndpoint(it) }.isFailure) }
    }
}
