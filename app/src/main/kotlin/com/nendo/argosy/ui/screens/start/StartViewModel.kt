package com.nendo.argosy.ui.screens.start

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.AppsRepository
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.util.DisplayAffinityHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class StartEvent {
    data class Open(val destination: StartDestination) : StartEvent()
    data class Launch(val intent: Intent, val options: Bundle?) : StartEvent()
}

@HiltViewModel
class StartViewModel @Inject constructor(
    private val appsRepository: AppsRepository,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val displayAffinityHelper: DisplayAffinityHelper,
    private val soundManager: SoundFeedbackManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(StartUiState())
    val uiState: StateFlow<StartUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<StartEvent>()
    val events: SharedFlow<StartEvent> = _events.asSharedFlow()

    private var installed: List<StartPickerApp> = emptyList()
    private var pinned: List<String> = emptyList()

    init {
        viewModelScope.launch {
            appsRepository.packageChanges.collect { loadApps() }
        }
        viewModelScope.launch {
            appPreferencesRepository.preferences.collect { prefs ->
                pinned = StartApps.resolve(prefs.startApps, installed.map { it.packageName }.toSet())
                publish()
            }
        }
    }

    private fun loadApps() {
        viewModelScope.launch {
            installed = appsRepository.getInstalledApps(includeSystemApps = true)
                .map { StartPickerApp(it.packageName, it.label) }
            val stored = appPreferencesRepository.preferences.first().startApps
            pinned = StartApps.resolve(stored, installed.map { it.packageName }.toSet())
            publish()
        }
    }

    private fun publish() {
        val labels = installed.associate { it.packageName to it.label }
        val hasStore = appsRepository.getLaunchIntent(StartApps.STORE_PACKAGE) != null
        _uiState.update { state ->
            val apps = pinned.map { StartTile.App(it, labels[it] ?: it) }
            val rows = startRows(apps, hasStore)
            state.copy(
                apps = apps,
                hasStore = hasStore,
                focus = clampFocus(rows, state.focus),
                picker = state.picker?.let { picker ->
                    val entries = StartApps.pickable(installed, pinned, context.packageName)
                    picker.copy(apps = entries, focusIndex = picker.focusIndex.coerceIn(0, entries.lastIndex.coerceAtLeast(0)))
                }
            )
        }
    }

    private fun savePinned(packages: List<String>) {
        pinned = packages
        publish()
        viewModelScope.launch { appPreferencesRepository.setStartApps(packages) }
    }

    fun activate(row: Int, column: Int) {
        val state = _uiState.value
        val tile = state.rows.getOrNull(row)?.getOrNull(column) ?: return
        _uiState.update { it.copy(focus = StartFocus(row, column)) }
        when (tile) {
            is StartTile.Destination -> viewModelScope.launch { _events.emit(StartEvent.Open(tile.destination)) }
            is StartTile.App -> launchPackage(tile.packageName)
            StartTile.AddApp -> openPicker()
            StartTile.Store -> launchPackage(StartApps.STORE_PACKAGE)
        }
    }

    private fun launchPackage(packageName: String) {
        val intent = appsRepository.getLaunchIntent(packageName) ?: return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val options = displayAffinityHelper.getAppLaunchOptions(
                preferredScreenKey = prefs.app.appDisplayTargets[packageName],
                occupiedDisplayId = DualScreenManagerHolder.instance?.emulatorDisplayId,
                defaultTarget = prefs.display.appsDisplayTarget
            )
            _events.emit(StartEvent.Launch(intent, options))
        }
    }

    fun openPicker() {
        val entries = StartApps.pickable(installed, pinned, context.packageName)
        _uiState.update { it.copy(picker = StartPicker(entries), menuFocusIndex = null) }
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun dismissPicker() {
        _uiState.update { it.copy(picker = null) }
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun pinFromPicker(index: Int) {
        val app = _uiState.value.picker?.apps?.getOrNull(index) ?: return
        savePinned(pinned + app.packageName)
        _uiState.update { state ->
            state.copy(picker = null, focus = StartFocus(1, pinned.lastIndex))
        }
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun openMenuAt(row: Int, column: Int) {
        if (_uiState.value.rows.getOrNull(row)?.getOrNull(column) !is StartTile.App) return
        _uiState.update { it.copy(focus = StartFocus(row, column), menuFocusIndex = 0) }
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun dismissMenu() {
        _uiState.update { it.copy(menuFocusIndex = null) }
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun selectMenuItem(item: StartAppMenuItem) {
        val state = _uiState.value
        val app = state.focusedApp ?: return
        _uiState.update { it.copy(menuFocusIndex = null) }
        when (item) {
            StartAppMenuItem.OPEN -> launchPackage(app.packageName)
            StartAppMenuItem.MOVE_LEFT, StartAppMenuItem.MOVE_RIGHT -> {
                val delta = if (item == StartAppMenuItem.MOVE_LEFT) -1 else 1
                val moved = StartApps.move(pinned, app.packageName, delta)
                savePinned(moved)
                _uiState.update { it.copy(focus = StartFocus(1, moved.indexOf(app.packageName))) }
            }
            StartAppMenuItem.REMOVE -> savePinned(pinned - app.packageName)
        }
    }

    fun createInputHandler(onDrawerToggle: () -> Unit): InputHandler = object : InputHandler {
        private fun step(rowDelta: Int, columnDelta: Int): InputResult {
            val state = _uiState.value
            val next = startFocusStep(state.rows, state.focus, rowDelta, columnDelta) ?: return InputResult.UNHANDLED
            _uiState.update { it.copy(focus = next) }
            return InputResult.HANDLED
        }

        override fun onUp(): InputResult = step(-1, 0)

        override fun onDown(): InputResult = step(1, 0)

        override fun onLeft(): InputResult = step(0, -1)

        override fun onRight(): InputResult = step(0, 1)

        override fun onConfirm(): InputResult {
            val focus = _uiState.value.focus
            activate(focus.row, focus.column)
            return InputResult.HANDLED
        }

        override fun onSecondaryAction(): InputResult {
            val state = _uiState.value
            if (state.focusedApp == null) return InputResult.UNHANDLED
            openMenuAt(state.focus.row, state.focus.column)
            return InputResult.HANDLED
        }

        override fun onSelect(): InputResult = onSecondaryAction()

        override fun onContextMenu(): InputResult {
            openPicker()
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult = InputResult.HANDLED

        override fun onMenu(): InputResult {
            onDrawerToggle()
            return InputResult.HANDLED
        }
    }

    fun createMenuInputHandler(): InputHandler = object : InputHandler {
        private fun move(delta: Int): InputResult {
            _uiState.update { state ->
                val focus = state.menuFocusIndex ?: return@update state
                state.copy(menuFocusIndex = (focus + delta).mod(StartAppMenuItem.entries.size))
            }
            return InputResult.HANDLED
        }

        override fun onUp(): InputResult = move(-1)

        override fun onDown(): InputResult = move(1)

        override fun onLeft(): InputResult = InputResult.HANDLED

        override fun onRight(): InputResult = InputResult.HANDLED

        override fun onConfirm(): InputResult {
            _uiState.value.menuFocusIndex?.let { StartAppMenuItem.entries.getOrNull(it) }?.let(::selectMenuItem)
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

    fun createPickerInputHandler(): InputHandler = object : InputHandler {
        private fun move(delta: Int): InputResult {
            _uiState.update { state ->
                val picker = state.picker ?: return@update state
                if (picker.apps.isEmpty()) return@update state
                state.copy(picker = picker.copy(focusIndex = (picker.focusIndex + delta).mod(picker.apps.size)))
            }
            return InputResult.HANDLED
        }

        override fun onUp(): InputResult = move(-1)

        override fun onDown(): InputResult = move(1)

        override fun onLeft(): InputResult = InputResult.HANDLED

        override fun onRight(): InputResult = InputResult.HANDLED

        override fun onConfirm(): InputResult {
            _uiState.value.picker?.let { pinFromPicker(it.focusIndex) }
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            dismissPicker()
            return InputResult.HANDLED
        }

        override fun onMenu(): InputResult = onBack()

        override fun onSecondaryAction(): InputResult = InputResult.HANDLED

        override fun onContextMenu(): InputResult = InputResult.HANDLED

        override fun onSelect(): InputResult = InputResult.HANDLED

        override fun onPrevSection(): InputResult = InputResult.HANDLED

        override fun onNextSection(): InputResult = InputResult.HANDLED
    }
}
