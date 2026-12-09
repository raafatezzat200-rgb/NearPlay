package com.nearplay.vpn

import com.nearplay.vpn.model.PingResult
import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.model.Region
import com.nearplay.vpn.model.Server
import com.nearplay.vpn.model.ServerWithPing

object TestData {
    const val OUTBOUND = """{"protocol":"vless","settings":{"vnext":[{"address":"203.0.113.5","port":443,"users":[{"id":"x","encryption":"none"}]}]}}"""

    fun server(
        id: String,
        country: String = "PL",
        region: Region? = Region.EU,
        protocol: Protocol = Protocol.WIREGUARD,
    ) = Server(
        id = id, name = id, country = country, countryName = country, city = "",
        region = region, protocol = protocol, host = "203.0.113.1", pingPort = 443,
        xrayOutbound = if (protocol == Protocol.XRAY) OUTBOUND else null,
        wgConfig = if (protocol == Protocol.WIREGUARD) "[Interface]\nPrivateKey = k\n[Peer]\nEndpoint = 203.0.113.1:51820" else null,
    )

    fun withPing(s: Server, ms: Int?, jitter: Int = 0, loss: Int = 0) =
        ServerWithPing(s, ms?.let { if (it < 0) PingResult.FAILED else PingResult(it, jitter, loss) })
}
