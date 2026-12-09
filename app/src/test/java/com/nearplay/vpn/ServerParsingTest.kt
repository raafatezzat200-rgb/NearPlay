package com.nearplay.vpn

import com.nearplay.vpn.data.ServerImporter
import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.model.Region
import com.nearplay.vpn.model.ServerList
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerParsingTest {
    @Test fun parsesListAndSkipsInvalidEntries() {
        val json = """
            {"gameDomains":["a.com"],"servers":[
              {"id":"1","country":"pl","region":"EU","protocol":"wireguard","host":"1.2.3.4","wgConfig":"[Interface]"},
              {"name":"missing id and host"}
            ]}
        """.trimIndent()
        val list = ServerList.parse(json)
        assertEquals(1, list.servers.size)
        assertEquals("PL", list.servers[0].country)
        assertEquals(Region.EU, list.servers[0].region)
        assertEquals(listOf("a.com"), list.gameDomains)
    }

    @Test fun serverJsonRoundTrip() {
        val s = TestData.server("rt", protocol = Protocol.XRAY)
        val back = com.nearplay.vpn.model.Server.fromJson(JSONObject(s.toJson()))
        // ترتيب مفاتيح JSON ممكن يتغيّر، فبنقارن الـ outbound بالمعنى
        assertTrue(JSONObject(s.xrayOutbound!!).similar(JSONObject(back.xrayOutbound!!)))
        assertEquals(s.copy(xrayOutbound = null, manual = false), back.copy(xrayOutbound = null))
    }

    @Test fun importsVlessRealityLink() {
        val link = "vless://123e4567-e89b-12d3-a456-426614174000@203.0.113.9:8443?encryption=none&flow=xtls-rprx-vision" +
            "&security=reality&sni=www.example.com&fp=chrome&pbk=PUBKEY&sid=ab12&type=tcp#Warsaw"
        val s = ServerImporter.parse(link, "PL", "بولندا", "Warsaw", Region.EU)
        assertEquals(Protocol.XRAY, s.protocol)
        assertEquals("203.0.113.9", s.host)
        assertEquals(8443, s.pingPort)
        assertEquals("Warsaw", s.name)
        val reality = JSONObject(s.xrayOutbound!!).getJSONObject("streamSettings").getJSONObject("realitySettings")
        assertEquals("PUBKEY", reality.getString("publicKey"))
        assertEquals("www.example.com", reality.getString("serverName"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsVlessWithInvalidUuid() {
        ServerImporter.parse("vless://not-a-uuid@1.2.3.4:443?security=reality&pbk=x", "PL", "", "", null)
    }

    @Test fun importsWireGuardConfig() {
        val conf = "[Interface]\nPrivateKey = abc\nAddress = 10.0.0.2/32\n\n[Peer]\nPublicKey = def\nEndpoint = 198.51.100.7:51820\nAllowedIPs = 0.0.0.0/0"
        val s = ServerImporter.parse(conf, "NL", "هولندا", "", Region.EU)
        assertEquals(Protocol.WIREGUARD, s.protocol)
        assertEquals("198.51.100.7", s.host)
        assertNull(s.xrayOutbound)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownFormat() {
        ServerImporter.parse("hello", "NL", "", "", null)
    }
}
