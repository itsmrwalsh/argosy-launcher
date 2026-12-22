package com.nendo.argosy.ui.screens.moonlight

import android.content.Intent
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.moonlight.HomeAssistantConnection
import com.nendo.argosy.data.model.moonlight.MoonlightHost
import com.nendo.argosy.data.model.moonlight.MoonlightHostStatus
import com.nendo.argosy.data.moonlight.MoonlightAddress
import com.nendo.argosy.data.moonlight.MoonlightClientLauncher
import com.nendo.argosy.data.moonlight.HomeAssistantServices
import com.nendo.argosy.data.moonlight.MoonlightHostRepository
import com.nendo.argosy.data.moonlight.WakeResult
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.util.DisplayAffinityHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MoonlightEntry(
    val hostUuid: String,
    val hostName: String,
    val status: MoonlightHostStatus,
    val game: String? = null,
    val canWake: Boolean = false
) {
    val key: String get() = "$hostUuid/${game.orEmpty()}"
}

enum class MoonlightMenuItem { OPEN, WAKE, PAIR, ADD_GAME, SET_UP_WAKE, REMOVE }

enum class MoonlightDialog { ADD_PC, ADD_GAME, HOME_ASSISTANT_URL, HOME_ASSISTANT_TOKEN, WAKE_ENTITY }

data class MoonlightUiState(
    val entries: List<MoonlightEntry> = emptyList(),
    val focusedIndex: Int = 0,
    val hasClient: Boolean = true,
    val menuFocusIndex: Int? = null,
    val dialog: MoonlightDialog? = null,
    val dialogText: String = "",
    val wakingHostUuid: String? = null
) {
    val focusedEntry: MoonlightEntry? get() = entries.getOrNull(focusedIndex)

    val menuItems: List<MoonlightMenuItem>
        get() = when {
            focusedEntry == null -> emptyList()
            focusedEntry?.game != null -> listOf(MoonlightMenuItem.OPEN, MoonlightMenuItem.REMOVE)
            focusedEntry?.canWake == true -> MoonlightMenuItem.entries
            else -> MoonlightMenuItem.entries - MoonlightMenuItem.WAKE
        }
}

sealed class MoonlightEvent {
    data class Launch(val intent: Intent, val options: Bundle?) : MoonlightEvent()
    data class Notice(@StringRes val messageRes: Int) : MoonlightEvent()
}

internal fun moonlightEntries(
    hosts: List<MoonlightHost>,
    statuses: Map<String, MoonlightHostStatus>
): List<MoonlightEntry> = hosts.flatMap { host ->
    val status = statuses[host.uuid] ?: MoonlightHostStatus.UNKNOWN
    val canWake = host.wakeEntity != null
    listOf(MoonlightEntry(host.uuid, host.name, status, canWake = canWake)) +
        host.games.map { MoonlightEntry(host.uuid, host.name, status, it, canWake) }
}

@HiltViewModel
class MoonlightViewModel @Inject constructor(
    private val repository: MoonlightHostRepository,
    private val launcher: MoonlightClientLauncher,
    private val preferencesRepository: UserPreferencesRepository,
    private val displayAffinityHelper: DisplayAffinityHelper,
    private val soundManager: SoundFeedbackManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(MoonlightUiState())
    val uiState: StateFlow<MoonlightUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MoonlightEvent>()
    val events: SharedFlow<MoonlightEvent> = _events.asSharedFlow()

    private var watchJob: Job? = null
    private var wakeJob: Job? = null
    private var pendingHomeAssistantUrl: String? = null

    init {
        viewModelScope.launch {
            combine(repository.hosts, repository.statuses, ::moonlightEntries).collect(::showEntries)
        }
    }

    fun onVisible() {
        if (watchJob?.isActive == true) return
        watchJob = viewModelScope.launch {
            val hasClient = launcher.installedClient() != null
            _uiState.update { it.copy(hasClient = hasClient) }
            repository.watch()
        }
    }

    fun onHidden() {
        watchJob?.cancel()
        watchJob = null
    }

    private fun showEntries(entries: List<MoonlightEntry>) {
        _uiState.update { state ->
            val kept = entries.indexOfFirst { it.key == state.focusedEntry?.key }
            state.copy(
                entries = entries,
                focusedIndex = if (kept >= 0) kept else state.focusedIndex.coerceIn(0, entries.lastIndex.coerceAtLeast(0)),
                menuFocusIndex = state.menuFocusIndex.takeIf { kept >= 0 }
            )
        }
    }

    fun openAt(index: Int) {
        val entry = _uiState.value.entries.getOrNull(index) ?: return
        _uiState.update { it.copy(focusedIndex = index) }
        if (entry.canWake && entry.status == MoonlightHostStatus.OFFLINE) {
            wake(entry, launchAfter = true)
        } else {
            launch(entry)
        }
    }

    private fun launch(entry: MoonlightEntry) {
        launchClient { client -> launcher.hostIntent(client, entry.hostUuid, entry.game) }
    }

    private fun wake(entry: MoonlightEntry, launchAfter: Boolean) {
        if (wakeJob?.isActive == true) return
        wakeJob = viewModelScope.launch {
            _uiState.update { it.copy(wakingHostUuid = entry.hostUuid) }
            val result = try {
                repository.wake(entry.hostUuid)
            } finally {
                _uiState.update { it.copy(wakingHostUuid = null) }
            }
            when (result) {
                WakeResult.ONLINE -> if (launchAfter) launch(entry)
                WakeResult.NOT_SET_UP -> _events.emit(MoonlightEvent.Notice(R.string.moonlight_wake_not_set_up))
                WakeResult.HOME_ASSISTANT_FAILED ->
                    _events.emit(MoonlightEvent.Notice(R.string.moonlight_wake_home_assistant_failed))
                WakeResult.TIMED_OUT -> _events.emit(MoonlightEvent.Notice(R.string.moonlight_wake_timed_out))
            }
        }
    }

    fun openMenuAt(index: Int) {
        if (_uiState.value.entries.getOrNull(index) == null) return
        _uiState.update { it.copy(focusedIndex = index, menuFocusIndex = 0) }
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun dismissMenu() {
        _uiState.update { it.copy(menuFocusIndex = null) }
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun openDialog(dialog: MoonlightDialog, text: String = "") {
        _uiState.update { it.copy(menuFocusIndex = null, dialog = dialog, dialogText = text) }
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun dismissDialog() = _uiState.update { it.copy(dialog = null, dialogText = "") }

    private fun startWakeSetup() {
        viewModelScope.launch {
            pendingHomeAssistantUrl = null
            openDialog(MoonlightDialog.HOME_ASSISTANT_URL, repository.homeAssistantConnection()?.url.orEmpty())
        }
    }

    fun submitDialog(text: String) {
        val state = _uiState.value
        val hostUuid = state.focusedEntry?.hostUuid
        dismissDialog()
        viewModelScope.launch {
            when (state.dialog) {
                MoonlightDialog.ADD_PC -> {
                    val added = MoonlightAddress.parse(text)?.let { repository.add(it) } ?: false
                    if (!added) _events.emit(MoonlightEvent.Notice(R.string.moonlight_add_pc_failed))
                }
                MoonlightDialog.ADD_GAME -> if (hostUuid != null) repository.addGame(hostUuid, text)
                MoonlightDialog.HOME_ASSISTANT_URL -> {
                    val url = HomeAssistantServices.normaliseUrl(text)
                    if (url == null) {
                        _events.emit(MoonlightEvent.Notice(R.string.moonlight_wake_url_invalid))
                    } else {
                        pendingHomeAssistantUrl = url
                        openDialog(MoonlightDialog.HOME_ASSISTANT_TOKEN)
                    }
                }
                MoonlightDialog.HOME_ASSISTANT_TOKEN -> {
                    val url = pendingHomeAssistantUrl ?: return@launch
                    val token = text.trim().ifEmpty { repository.homeAssistantConnection()?.token.orEmpty() }
                    if (token.isEmpty()) {
                        _events.emit(MoonlightEvent.Notice(R.string.moonlight_wake_token_missing))
                    } else {
                        repository.setHomeAssistantConnection(HomeAssistantConnection(url, token))
                        val current = repository.hosts.value.firstOrNull { it.uuid == hostUuid }?.wakeEntity
                        openDialog(MoonlightDialog.WAKE_ENTITY, current.orEmpty())
                    }
                }
                MoonlightDialog.WAKE_ENTITY -> if (hostUuid != null) {
                    when {
                        text.isBlank() -> repository.setWakeEntity(hostUuid, null)
                        HomeAssistantServices.isEntityId(text) -> {
                            repository.setWakeEntity(hostUuid, text)
                            _events.emit(MoonlightEvent.Notice(R.string.moonlight_wake_saved))
                        }
                        else -> _events.emit(MoonlightEvent.Notice(R.string.moonlight_wake_entity_invalid))
                    }
                }
                null -> Unit
            }
        }
    }

    fun selectMenuItem(item: MoonlightMenuItem) {
        val state = _uiState.value
        val entry = state.focusedEntry ?: return
        when (item) {
            MoonlightMenuItem.OPEN -> {
                dismissMenu()
                openAt(state.focusedIndex)
            }
            MoonlightMenuItem.WAKE -> {
                dismissMenu()
                wake(entry, launchAfter = false)
            }
            MoonlightMenuItem.SET_UP_WAKE -> {
                _uiState.update { it.copy(menuFocusIndex = null) }
                startWakeSetup()
            }
            MoonlightMenuItem.PAIR -> {
                dismissMenu()
                launchClient(launcher::clientIntent)
            }
            MoonlightMenuItem.ADD_GAME -> openDialog(MoonlightDialog.ADD_GAME)
            MoonlightMenuItem.REMOVE -> {
                dismissMenu()
                viewModelScope.launch {
                    if (entry.game == null) {
                        repository.remove(entry.hostUuid)
                    } else {
                        repository.removeGame(entry.hostUuid, entry.game)
                    }
                }
            }
        }
    }

    private fun launchClient(intentFor: (String) -> Intent?) {
        viewModelScope.launch {
            val client = launcher.installedClient()
            val intent = client?.let(intentFor)
            if (intent == null) {
                _uiState.update { it.copy(hasClient = client != null) }
                _events.emit(MoonlightEvent.Notice(R.string.moonlight_client_missing))
                return@launch
            }
            val prefs = preferencesRepository.preferences.first()
            val options = displayAffinityHelper.getAppLaunchOptions(
                preferredScreenKey = prefs.app.appDisplayTargets[client],
                occupiedDisplayId = DualScreenManagerHolder.instance?.emulatorDisplayId,
                defaultTarget = prefs.display.appsDisplayTarget
            )
            _events.emit(MoonlightEvent.Launch(intent, options))
        }
    }

    fun createInputHandler(onDrawerToggle: () -> Unit, onExit: () -> Unit): InputHandler = object : InputHandler {
        private fun move(delta: Int): InputResult {
            val count = _uiState.value.entries.size
            if (count == 0) return InputResult.UNHANDLED
            _uiState.update { it.copy(focusedIndex = (it.focusedIndex + delta).mod(count)) }
            return InputResult.HANDLED
        }

        override fun onUp(): InputResult = move(-1)

        override fun onDown(): InputResult = move(1)

        override fun onConfirm(): InputResult {
            if (_uiState.value.entries.isEmpty()) openDialog(MoonlightDialog.ADD_PC) else openAt(_uiState.value.focusedIndex)
            return InputResult.HANDLED
        }

        override fun onSecondaryAction(): InputResult {
            openMenuAt(_uiState.value.focusedIndex)
            return InputResult.HANDLED
        }

        override fun onSelect(): InputResult = onSecondaryAction()

        override fun onContextMenu(): InputResult {
            openDialog(MoonlightDialog.ADD_PC)
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            onExit()
            return InputResult.HANDLED
        }

        override fun onMenu(): InputResult {
            onDrawerToggle()
            return InputResult.HANDLED
        }
    }

    fun createMenuInputHandler(): InputHandler = object : InputHandler {
        private fun move(delta: Int): InputResult {
            _uiState.update { state ->
                val focus = state.menuFocusIndex ?: return@update state
                state.copy(menuFocusIndex = (focus + delta).mod(state.menuItems.size.coerceAtLeast(1)))
            }
            return InputResult.HANDLED
        }

        override fun onUp(): InputResult = move(-1)

        override fun onDown(): InputResult = move(1)

        override fun onLeft(): InputResult = InputResult.HANDLED

        override fun onRight(): InputResult = InputResult.HANDLED

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            state.menuFocusIndex?.let { state.menuItems.getOrNull(it) }?.let(::selectMenuItem)
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            dismissMenu()
            return InputResult.HANDLED
        }

        override fun onMenu(): InputResult = onBack()

        override fun onSecondaryAction(): InputResult = onBack()

        override fun onContextMenu(): InputResult = InputResult.HANDLED

        override fun onSelect(): InputResult = onBack()

        override fun onPrevSection(): InputResult = InputResult.HANDLED

        override fun onNextSection(): InputResult = InputResult.HANDLED
    }
}
