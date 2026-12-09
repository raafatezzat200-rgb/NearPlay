#!/usr/bin/env bash
# =====================================================================
#  NearPlay — تجهيز سيرفر حقيقي (Ubuntu 22.04/24.04 أو Debian 12)
#  بيسطّب على نفس السيرفر:
#    - WireGuard   على UDP 51820  (الأسرع والأقل بينج للألعاب)
#    - VLESS Reality (sing-box) على TCP 443 (احتياطي لو WireGuard اتحجب،
#      وكمان منفذ 443/TCP ده اللي التطبيق بيقيس عليه البينج)
#  وفي الآخر بيطبع جزء JSON تلصقه في servers.json
#
#  الاستخدام (كـ root):
#    bash setup-server.sh PL "Poland" "Warsaw" EU
# =====================================================================
set -euo pipefail

CC="${1:-XX}"; COUNTRY="${2:-Unknown}"; CITY="${3:-}"; REGION="${4:-EU}"
SNI="www.microsoft.com"     # موقع حقيقي كبير بيدعم TLS 1.3 (واجهة Reality)
WG_PORT=51820
WG_NET="10.66.66"

[ "$(id -u)" -eq 0 ] || { echo "شغّل السكربت كـ root"; exit 1; }

echo ">> تحديث وتثبيت الأدوات"
export DEBIAN_FRONTEND=noninteractive
apt-get update -y
apt-get install -y curl jq wireguard iptables openssl

PUBLIC_IP="$(curl -4 -fsS https://api.ipify.org || hostname -I | awk '{print $1}')"
WAN_IF="$(ip -4 route show default | awk '{print $5; exit}')"
echo ">> IP: $PUBLIC_IP  | واجهة الشبكة: $WAN_IF"

# ------------------------------------------------------------ تحسينات الشبكة
cat > /etc/sysctl.d/99-nearplay.conf <<EOF
net.ipv4.ip_forward=1
net.core.default_qdisc=fq
net.ipv4.tcp_congestion_control=bbr
EOF
sysctl --system >/dev/null

# ------------------------------------------------------------ WireGuard
umask 077
mkdir -p /etc/wireguard
SERVER_PRIV="$(wg genkey)"; SERVER_PUB="$(echo "$SERVER_PRIV" | wg pubkey)"
CLIENT_PRIV="$(wg genkey)"; CLIENT_PUB="$(echo "$CLIENT_PRIV" | wg pubkey)"

cat > /etc/wireguard/wg0.conf <<EOF
[Interface]
Address = ${WG_NET}.1/24
ListenPort = ${WG_PORT}
PrivateKey = ${SERVER_PRIV}
PostUp = iptables -t nat -A POSTROUTING -s ${WG_NET}.0/24 -o ${WAN_IF} -j MASQUERADE; iptables -A FORWARD -i wg0 -j ACCEPT; iptables -A FORWARD -o wg0 -j ACCEPT
PostDown = iptables -t nat -D POSTROUTING -s ${WG_NET}.0/24 -o ${WAN_IF} -j MASQUERADE; iptables -D FORWARD -i wg0 -j ACCEPT; iptables -D FORWARD -o wg0 -j ACCEPT

[Peer]
PublicKey = ${CLIENT_PUB}
AllowedIPs = ${WG_NET}.2/32
EOF

systemctl enable --now wg-quick@wg0
systemctl restart wg-quick@wg0

CLIENT_WG="[Interface]
PrivateKey = ${CLIENT_PRIV}
Address = ${WG_NET}.2/32
DNS = 1.1.1.1, 8.8.8.8
MTU = 1420

[Peer]
PublicKey = ${SERVER_PUB}
Endpoint = ${PUBLIC_IP}:${WG_PORT}
AllowedIPs = 0.0.0.0/0, ::/0
PersistentKeepalive = 25"

# ------------------------------------------------------------ sing-box (VLESS Reality)
echo ">> تثبيت sing-box من المصدر الرسمي"
bash <(curl -fsSL https://sing-box.app/deb-install.sh)

UUID="$(sing-box generate uuid)"
KEYS="$(sing-box generate reality-keypair)"
R_PRIV="$(echo "$KEYS" | awk '/PrivateKey/ {print $2}')"
R_PUB="$(echo "$KEYS" | awk '/PublicKey/ {print $2}')"
SID="$(openssl rand -hex 8)"

mkdir -p /etc/sing-box
cat > /etc/sing-box/config.json <<EOF
{
  "log": { "level": "warn" },
  "inbounds": [
    {
      "type": "vless",
      "tag": "vless-in",
      "listen": "::",
      "listen_port": 443,
      "users": [ { "uuid": "${UUID}", "flow": "xtls-rprx-vision" } ],
      "tls": {
        "enabled": true,
        "server_name": "${SNI}",
        "reality": {
          "enabled": true,
          "handshake": { "server": "${SNI}", "server_port": 443 },
          "private_key": "${R_PRIV}",
          "short_id": [ "${SID}" ]
        }
      }
    }
  ],
  "outbounds": [ { "type": "direct", "tag": "direct" } ]
}
EOF
sing-box check -c /etc/sing-box/config.json
systemctl enable --now sing-box
systemctl restart sing-box

# ------------------------------------------------------------ الجدار الناري
if command -v ufw >/dev/null && ufw status | grep -q "Status: active"; then
  ufw allow 443/tcp
  ufw allow ${WG_PORT}/udp
fi

# ------------------------------------------------------------ مخرجات للتطبيق
ID_BASE="$(echo "${CC}-${CITY:-srv}" | tr '[:upper:] ' '[:lower:]-')"
XRAY_OUT="$(jq -n --arg ip "$PUBLIC_IP" --arg uuid "$UUID" --arg sni "$SNI" --arg pbk "$R_PUB" --arg sid "$SID" '{
  protocol: "vless",
  settings: { vnext: [ { address: $ip, port: 443, users: [ { id: $uuid, encryption: "none", flow: "xtls-rprx-vision" } ] } ] },
  streamSettings: { network: "tcp", security: "reality",
    realitySettings: { serverName: $sni, fingerprint: "chrome", publicKey: $pbk, shortId: $sid, spiderX: "/" } }
}')"

echo
echo "================= الصق السيرفرين دول جوه \"servers\" في servers.json ================="
jq -n \
  --arg id "$ID_BASE" --arg cc "$CC" --arg cn "$COUNTRY" --arg city "$CITY" --arg region "$REGION" \
  --arg ip "$PUBLIC_IP" --arg wg "$CLIENT_WG" --argjson xo "$XRAY_OUT" '[
  { id: ($id + "-wg"), name: ($city + " WireGuard"), country: $cc, countryName: $cn, city: $city, region: $region,
    protocol: "wireguard", host: $ip, pingPort: 443, wgConfig: $wg },
  { id: ($id + "-xray"), name: ($city + " Reality"), country: $cc, countryName: $cn, city: $city, region: $region,
    protocol: "xray", host: $ip, pingPort: 443, xrayOutbound: $xo }
]'
echo
echo "================= أو ضيفهم يدوي من التطبيق ================="
echo "--- WireGuard (الصق النص كله):"
echo "$CLIENT_WG"
echo
echo "--- رابط Reality:"
echo "vless://${UUID}@${PUBLIC_IP}:443?encryption=none&flow=xtls-rprx-vision&security=reality&sni=${SNI}&fp=chrome&pbk=${R_PUB}&sid=${SID}&type=tcp#${CITY:-NearPlay}"
