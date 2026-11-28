package fr.opencarbu.data

import kotlin.test.Test
import kotlin.test.assertEquals

class FeedConfigTest {
    @Test
    fun displaysOnlyTheDomainName() {
        assertEquals("data.economie.gouv.fr", FeedConfig.hostOf(FeedConfig.url))
        assertEquals("data.gouv.fr", FeedConfig.hostOf(FeedConfig.NAMES_URL))
        assertEquals("example.org", FeedConfig.hostOf("https://example.org:8080/a?b=c"))
    }

    @Test
    fun alertUrlAsksOnlyForTheGivenStations() {
        val url = FeedConfig.urlForStations(listOf(19300002L, 1000001L))
        assertEquals(FeedConfig.url + "&where=id%20in%20%281000001%2C%2019300002%29", url)
    }
}
