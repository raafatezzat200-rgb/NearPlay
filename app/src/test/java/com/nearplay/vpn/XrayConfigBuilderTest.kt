package com.nearplay.vpn

import com.nearplay.vpn.data.AppSettings
import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.vpn.XrayConfigBuilder
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XrayConfigBuilderTest {
    private val server = TestData.server("x", protocol = Protocol.XRAY)

    private fun rules(json: String) = JSONObject(json).getJSONObject("routing").getJSONArray("rules")

    @Test fun buildsTunInboundAndTaggedProxy() {
        val cfg = JSONObject(XrayConfigBuilder.build(server, AppSettings(), emptyList(), geoIpAvailable = false))
        assertEquals("tun", cfg.getJSONArray("inbounds").getJSONObject(0).getString("protocol"))
        assertEquals("proxy", cfg.getJSONArray("outbounds").getJSONObject(0).getString("tag"))
    }

    @Test fun noGeoRulesWhenFilterOff() {
        val r = rules(XrayConfigBuilder.build(server, AppSettings(), emptyList(), geoIpAvailable = false))
        assertEquals(2, r.length()) // private → direct, DNS → proxy
    }

    @Test fun geoFilterAddsAllowAndBlockRules() {
        val s = AppSettings(gameMode = true, gameApps = setOf("g"), gameGeoFilter = true, gameGeoCountries = setOf("eg"))
        val r = rules(XrayConfigBuilder.build(server, s, listOf("login.example.com"), geoIpAvailable = true))
        assertEquals("block", r.getJSONObject(r.length() - 1).getString("outboundTag"))
        assertTrue(r.toString().contains("geoip:eg"))
        assertTrue(r.toString().contains("domain:login.example.com"))
    }

    @Test(expected = IllegalStateException::class)
    fun geoFilterWithoutGeoIpFailsClearly() {
        val s = AppSettings(gameMode = true, gameApps = setOf("g"), gameGeoFilter = true)
        XrayConfigBuilder.build(server, s, emptyList(), geoIpAvailable = false)
    }

    @Test(expected = IllegalArgumentException::class)
    fun wireGuardServerIsRejected() {
        XrayConfigBuilder.build(TestData.server("w"), AppSettings(), emptyList(), geoIpAvailable = false)
    }
}
