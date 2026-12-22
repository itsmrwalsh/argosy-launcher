package com.nendo.argosy.data.moonlight

import com.nendo.argosy.data.model.moonlight.HomeAssistantConnection
import com.nendo.argosy.data.model.moonlight.MoonlightEndpoint
import com.nendo.argosy.data.model.moonlight.MoonlightHost
import com.nendo.argosy.data.model.moonlight.MoonlightHostStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MoonlightHostRepository @Inject constructor(
    private val store: MoonlightHostStore,
    private val discovery: MoonlightDiscovery,
    private val serverInfo: MoonlightServerInfoClient,
    private val homeAssistant: HomeAssistantClient
) {
    private val writeLock = Mutex()
    private var loaded = false

    private val _hosts = MutableStateFlow<List<MoonlightHost>>(emptyList())
    val hosts: StateFlow<List<MoonlightHost>> = _hosts.asStateFlow()

    private val _statuses = MutableStateFlow<Map<String, MoonlightHostStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, MoonlightHostStatus>> = _statuses.asStateFlow()

    /**
     * Searches the network and keeps every known PC's status current until the caller is cancelled.
     */
    suspend fun watch() = coroutineScope {
        change { it }
        launch { discovery.endpoints().collect { add(it) } }
        while (isActive) {
            _hosts.value.map { host -> async { refresh(host) } }.awaitAll()
            delay(STATUS_INTERVAL_MS)
        }
    }

    /**
     * Remembers the PC answering at [endpoint]. False when no GameStream host answers there.
     */
    suspend fun add(endpoint: MoonlightEndpoint): Boolean {
        val info = serverInfo.fetch(endpoint) ?: return false
        change { MoonlightHosts.merge(it, info, endpoint) }
        publish(info)
        return true
    }

    suspend fun remove(uuid: String) = change { hosts -> hosts.filterNot { it.uuid == uuid } }

    suspend fun addGame(uuid: String, name: String) = change { MoonlightHosts.addGame(it, uuid, name) }

    suspend fun removeGame(uuid: String, name: String) = change { MoonlightHosts.removeGame(it, uuid, name) }

    suspend fun setWakeEntity(uuid: String, entityId: String?) = change { hosts ->
        hosts.map { if (it.uuid == uuid) it.copy(wakeEntity = entityId?.trim()?.ifEmpty { null }) else it }
    }

    suspend fun homeAssistantConnection(): HomeAssistantConnection? = store.readHomeAssistant()

    suspend fun setHomeAssistantConnection(connection: HomeAssistantConnection) =
        store.writeHomeAssistant(connection)

    /**
     * Asks Home Assistant to power on the PC, then waits until it answers, at most [timeoutMs].
     */
    suspend fun wake(uuid: String, timeoutMs: Long = WAKE_TIMEOUT_MS): WakeResult {
        val host = _hosts.value.firstOrNull { it.uuid == uuid } ?: return WakeResult.NOT_SET_UP
        val entity = host.wakeEntity ?: return WakeResult.NOT_SET_UP
        val connection = store.readHomeAssistant() ?: return WakeResult.NOT_SET_UP
        if (!homeAssistant.activate(connection, entity)) return WakeResult.HOME_ASSISTANT_FAILED
        val online = withTimeoutOrNull(timeoutMs) {
            refresh(host)
            while (!isAwake(uuid)) {
                delay(WAKE_POLL_MS)
                refresh(host)
            }
            true
        }
        return if (online == true) WakeResult.ONLINE else WakeResult.TIMED_OUT
    }

    private fun isAwake(uuid: String): Boolean = _statuses.value[uuid].let {
        it == MoonlightHostStatus.ONLINE || it == MoonlightHostStatus.STREAMING
    }

    private suspend fun refresh(host: MoonlightHost) {
        val info = serverInfo.fetch(MoonlightEndpoint(host.address, host.port))
        if (info?.uuid == host.uuid) {
            publish(info)
        } else {
            _statuses.update { it + (host.uuid to MoonlightHostStatus.OFFLINE) }
        }
    }

    private fun publish(info: MoonlightServerInfo) {
        val status = if (info.isStreaming) MoonlightHostStatus.STREAMING else MoonlightHostStatus.ONLINE
        _statuses.update { it + (info.uuid to status) }
    }

    private suspend fun change(transform: (List<MoonlightHost>) -> List<MoonlightHost>) = writeLock.withLock {
        if (!loaded) {
            _hosts.value = store.read()
            loaded = true
        }
        val current = _hosts.value
        val next = transform(current)
        if (next != current) {
            store.write(next)
            _hosts.value = next
        }
    }

    private companion object {
        const val STATUS_INTERVAL_MS = 10_000L
        const val WAKE_TIMEOUT_MS = 150_000L
        const val WAKE_POLL_MS = 3_000L
    }
}

enum class WakeResult { ONLINE, NOT_SET_UP, HOME_ASSISTANT_FAILED, TIMED_OUT }

object MoonlightHosts {
    /**
     * [hosts] with the PC described by [info] added or moved to [endpoint]. Its game shortcuts stay.
     */
    fun merge(
        hosts: List<MoonlightHost>,
        info: MoonlightServerInfo,
        endpoint: MoonlightEndpoint
    ): List<MoonlightHost> {
        val known = hosts.any { it.uuid == info.uuid }
        if (!known) return hosts + MoonlightHost(info.uuid, info.name, endpoint.address, endpoint.port)
        return hosts.map { host ->
            if (host.uuid != info.uuid) return@map host
            host.copy(name = info.name, address = endpoint.address, port = endpoint.port)
        }
    }

    fun addGame(hosts: List<MoonlightHost>, uuid: String, name: String): List<MoonlightHost> {
        val game = name.trim()
        if (game.isEmpty()) return hosts
        return hosts.map { host ->
            val exists = host.games.any { it.equals(game, ignoreCase = true) }
            if (host.uuid != uuid || exists) host else host.copy(games = host.games + game)
        }
    }

    fun removeGame(hosts: List<MoonlightHost>, uuid: String, name: String): List<MoonlightHost> =
        hosts.map { host -> if (host.uuid == uuid) host.copy(games = host.games - name) else host }
}
