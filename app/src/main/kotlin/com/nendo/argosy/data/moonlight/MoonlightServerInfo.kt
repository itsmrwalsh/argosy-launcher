package com.nendo.argosy.data.moonlight

import com.nendo.argosy.data.model.moonlight.MoonlightEndpoint

const val MOONLIGHT_HTTP_PORT = 47989

data class MoonlightServerInfo(val uuid: String, val name: String, val isStreaming: Boolean)

object MoonlightServerInfoParser {
    private const val BUSY_SUFFIX = "_SERVER_BUSY"

    /**
     * The host described by a `/serverinfo` reply, or null when the reply names no host id.
     */
    fun parse(xml: String): MoonlightServerInfo? {
        val uuid = tag(xml, "uniqueid")?.takeIf { it.isNotBlank() } ?: return null
        return MoonlightServerInfo(
            uuid = uuid,
            name = tag(xml, "hostname")?.takeIf { it.isNotBlank() } ?: uuid,
            isStreaming = tag(xml, "state").orEmpty().endsWith(BUSY_SUFFIX)
        )
    }

    private fun tag(xml: String, name: String): String? =
        Regex("<$name>([^<]*)</$name>").find(xml)?.groupValues?.get(1)?.trim()?.let(::unescape)

    private fun unescape(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}

object MoonlightAddress {
    private val portRange = 1..65535

    /**
     * The endpoint typed by the player: a host name, an IPv4 address or an IPv6 address, with an
     * optional port. An IPv6 address needs square brackets to carry one. Null when it is not usable.
     */
    fun parse(input: String): MoonlightEndpoint? {
        val text = input.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        if (text.isEmpty() || text.any { it.isWhitespace() || it == '/' }) return null
        if (text.startsWith("[")) {
            val address = text.substringAfter('[').substringBefore(']', "")
            return endpoint(address, text.substringAfter(']', ""))
        }
        if (text.count { it == ':' } > 1) return MoonlightEndpoint(text, MOONLIGHT_HTTP_PORT)
        val address = text.substringBefore(':')
        return endpoint(address, text.removePrefix(address))
    }

    private fun endpoint(address: String, suffix: String): MoonlightEndpoint? {
        if (address.isEmpty()) return null
        if (suffix.isEmpty()) return MoonlightEndpoint(address, MOONLIGHT_HTTP_PORT)
        if (!suffix.startsWith(":")) return null
        val port = suffix.drop(1).toIntOrNull()?.takeIf { it in portRange } ?: return null
        return MoonlightEndpoint(address, port)
    }
}
