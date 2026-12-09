package com.nearplay.vpn

import com.nearplay.vpn.vpn.WgConfigRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WgConfigRulesTest {
    private val conf = "[Interface]\nPrivateKey = k\nExcludedApplications = old.app\n\n[Peer]\nEndpoint = 1.2.3.4:51820"

    @Test fun gameModeIncludesOnlyGames() {
        val out = WgConfigRules.apply(conf, gameMode = true, gameApps = setOf("jp.konami.efootball"), excludedApps = emptySet(), selfPackage = "me")
        assertTrue(out.contains("IncludedApplications = jp.konami.efootball"))
        assertFalse(out.contains("ExcludedApplications"))
    }

    @Test fun normalModeAlwaysExcludesSelfAndReplacesOldRule() {
        val out = WgConfigRules.apply(conf, gameMode = false, gameApps = emptySet(), excludedApps = setOf("bank.app"), selfPackage = "me")
        assertTrue(out.contains("ExcludedApplications = bank.app, me"))
        assertFalse(out.contains("old.app"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingInterfaceSectionFails() {
        WgConfigRules.apply("[Peer]\nEndpoint = x", false, emptySet(), emptySet(), "me")
    }
}

class WgEndpointTest {
    private val conf = "[Interface]\nPrivateKey = k\n\n[Peer]\nPublicKey = p\nEndpoint = engage.example.com:2408\nAllowedIPs = 0.0.0.0/0"

    @Test fun readsAndReplacesEndpoint() {
        org.junit.Assert.assertEquals("engage.example.com:2408", WgConfigRules.endpoint(conf))
        val swapped = WgConfigRules.withEndpoint(conf, "162.159.192.1:500")
        org.junit.Assert.assertEquals("162.159.192.1:500", WgConfigRules.endpoint(swapped))
    }

    @Test fun addsKeepaliveOnlyOnceInsidePeer() {
        val once = WgConfigRules.ensureKeepalive(conf)
        assertTrue(once.contains("PersistentKeepalive = 25"))
        org.junit.Assert.assertEquals(once, WgConfigRules.ensureKeepalive(once))
        // لازم يكون بعد [Peer] مش جوه [Interface]
        assertTrue(once.indexOf("PersistentKeepalive") > once.indexOf("[Peer]"))
    }
}
