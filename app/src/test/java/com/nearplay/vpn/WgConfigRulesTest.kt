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
