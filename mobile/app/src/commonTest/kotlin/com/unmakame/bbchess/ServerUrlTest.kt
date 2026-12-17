package com.unmakame.bbchess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerUrlTest {
    @Test
    fun normalizesHostAndPort() {
        assertEquals("https://club.example", serverOrigin(" HTTPS://Club.Example:443/ "))
        assertEquals("https://club.example:8443", serverOrigin("https://club.example:8443"))
    }

    @Test
    fun rejectsInvalidServerAddresses() {
        for (address in listOf(
            "http://club.example", "https://club.example/training", "https://club.example?play=1",
            "https://user@club.example", "https://club.example:0", "https://club.example:65536"
        )) {
            assertNull(serverOrigin(address), address)
        }
    }

    @Test
    fun matchesOnlyTheConfiguredOrigin() {
        val server = "https://club.example"
        for (url in listOf(server, "$server/training", "$server?play=1", "$server/#top")) {
            assertTrue(isClubUrl(url, server), url)
        }
        for (url in listOf("$server.other.example", "$server@other.example", "$server:8443", "http://club.example/")) {
            assertFalse(isClubUrl(url, server), url)
        }
    }
}
