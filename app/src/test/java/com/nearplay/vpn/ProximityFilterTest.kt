package com.nearplay.vpn

import com.nearplay.vpn.data.AppSettings
import com.nearplay.vpn.data.ProximityFilter
import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.model.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProximityFilterTest {
    private val pl = TestData.server("pl", "PL", Region.EU)
    private val nl = TestData.server("nl", "NL", Region.EU)
    private val us = TestData.server("us", "US", Region.NA)
    private val eg = TestData.server("eg", "EG", Region.ME, Protocol.XRAY)

    private val list = listOf(
        TestData.withPing(pl, 70),
        TestData.withPing(nl, 45),
        TestData.withPing(us, 180),
        TestData.withPing(eg, 20),
    )

    @Test fun strictModeHidesServersAbovePingLimit() {
        val out = ProximityFilter.apply(list, AppSettings(maxPingMs = 80, strictProximity = true))
        assertEquals(listOf("eg", "nl", "pl"), out.visible.map { it.server.id })
        assertEquals(1, out.hiddenByPing)
    }

    @Test fun nonStrictModeShowsAllSortedByScore() {
        val out = ProximityFilter.apply(list, AppSettings(maxPingMs = 80, strictProximity = false))
        assertEquals(listOf("eg", "nl", "pl", "us"), out.visible.map { it.server.id })
    }

    @Test fun regionAllowListAndBlockedCountries() {
        val s = AppSettings(allowedRegions = setOf("EU"), blockedCountries = setOf("NL"), strictProximity = false)
        val out = ProximityFilter.apply(list, s)
        assertEquals(listOf("pl"), out.visible.map { it.server.id })
    }

    @Test fun explicitCountryOverridesRegionFilters() {
        val s = AppSettings(preferredCountry = "NL", allowedRegions = setOf("ME"), blockedCountries = setOf("NL"))
        assertTrue(ProximityFilter.policyAllows(nl, s))
        assertFalse(ProximityFilter.policyAllows(pl, s))
    }

    @Test fun rankForConnectNeverReturnsFarOrDeadServersInStrictMode() {
        val withDead = list + TestData.withPing(TestData.server("dead"), -1)
        val ranked = ProximityFilter.rankForConnect(withDead, AppSettings(maxPingMs = 60, strictProximity = true))
        assertEquals(listOf("eg", "nl"), ranked.map { it.server.id })
    }

    @Test fun jitterAndLossAffectRanking() {
        val stable = TestData.withPing(TestData.server("a"), 50, jitter = 2)
        val shaky = TestData.withPing(TestData.server("b"), 45, jitter = 30)
        val ranked = ProximityFilter.rankForConnect(listOf(shaky, stable), AppSettings(strictProximity = false))
        assertEquals("a", ranked.first().server.id)
    }

    @Test fun protocolFilter() {
        val out = ProximityFilter.apply(list, AppSettings(protocolFilter = Protocol.XRAY, strictProximity = false))
        assertEquals(listOf("eg"), out.visible.map { it.server.id })
    }
}
