package com.hatcorp.controldqs.engine

/** How ctrld talks to Control D. The values are the strings ctrld's `--proto` flag accepts. */
enum class UpstreamProtocol(val ctrldValue: String) {
    /** DNS-over-HTTPS (HTTP/2 over TCP 443). Works on every network. */
    DOH("doh"),

    /** DNS-over-HTTPS/3 (HTTP/3 over QUIC, UDP 443). Faster, but some networks block UDP 443. */
    DOH3("doh3"),
}
