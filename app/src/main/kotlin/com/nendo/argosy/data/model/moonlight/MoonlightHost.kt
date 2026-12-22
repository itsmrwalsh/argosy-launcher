package com.nendo.argosy.data.model.moonlight

import com.squareup.moshi.JsonClass

/**
 * A PC running a GameStream host such as Sunshine or Apollo. [uuid] is the id the host reports for
 * itself, which is also the key Moonlight stores it under. [wakeEntity] is the Home Assistant entity
 * that powers it on, such as button.home_pc_wake, or null when none is set.
 */
@JsonClass(generateAdapter = true)
data class MoonlightHost(
    val uuid: String,
    val name: String,
    val address: String,
    val port: Int,
    val games: List<String> = emptyList(),
    val wakeEntity: String? = null
)

@JsonClass(generateAdapter = true)
data class MoonlightHostList(val hosts: List<MoonlightHost> = emptyList())

enum class MoonlightHostStatus { UNKNOWN, OFFLINE, ONLINE, STREAMING }

data class MoonlightEndpoint(val address: String, val port: Int)

/**
 * Where Home Assistant answers and the long-lived access token Argosy calls it with.
 */
data class HomeAssistantConnection(val url: String, val token: String)
