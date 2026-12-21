package com.nendo.argosy.data.model.moonlight

import com.squareup.moshi.JsonClass

/**
 * A PC running a GameStream host such as Sunshine or Apollo. [uuid] is the id the host reports for
 * itself, which is also the key Moonlight stores it under.
 */
@JsonClass(generateAdapter = true)
data class MoonlightHost(
    val uuid: String,
    val name: String,
    val address: String,
    val port: Int,
    val games: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MoonlightHostList(val hosts: List<MoonlightHost> = emptyList())

enum class MoonlightHostStatus { UNKNOWN, OFFLINE, ONLINE, STREAMING }

data class MoonlightEndpoint(val address: String, val port: Int)
