package com.nendo.argosy.ui.screens.moonlight

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nendo.argosy.R
import com.nendo.argosy.data.model.moonlight.MoonlightHostStatus
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.collections.dialogs.CollectionNameDialog
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.reducedMotion

@Composable
fun MoonlightScreen(
    onBack: () -> Unit,
    onDrawerToggle: () -> Unit,
    viewModel: MoonlightViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MoonlightEvent.Launch -> try {
                    context.startActivity(event.intent, event.options)
                } catch (error: RuntimeException) {
                    Log.e("MoonlightScreen", "Failed to open Moonlight", error)
                    Toast.makeText(context, R.string.moonlight_launch_failed, Toast.LENGTH_SHORT).show()
                }
                is MoonlightEvent.Notice ->
                    Toast.makeText(context, event.messageRes, Toast.LENGTH_LONG).show()
            }
        }
    }

    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onDrawerToggle) {
        viewModel.createInputHandler(onDrawerToggle = onDrawerToggle, onExit = onBack)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MOONLIGHT)
                    viewModel.onVisible()
                }
                Lifecycle.Event.ON_PAUSE -> viewModel.onHidden()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MOONLIGHT)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onHidden()
        }
    }
    val menuInputHandler = remember(viewModel) { viewModel.createMenuInputHandler() }
    ModalInputEffect(active = uiState.menuFocusIndex != null, handler = menuInputHandler)

    Column(modifier = Modifier.fillMaxSize()) {
        MoonlightHeader(onAddPc = { viewModel.openDialog(MoonlightDialog.ADD_PC) })
        if (uiState.entries.isEmpty()) {
            MoonlightEmpty(hasClient = uiState.hasClient, modifier = Modifier.weight(1f))
        } else {
            MoonlightList(
                uiState = uiState,
                onOpen = viewModel::openAt,
                onMenu = viewModel::openMenuAt,
                modifier = Modifier.weight(1f)
            )
        }
        FooterHints(
            hints = buildList {
                add(InputButton.X to stringResource(R.string.moonlight_action_add_pc))
                if (uiState.entries.isNotEmpty()) add(InputButton.Y to stringResource(R.string.moonlight_hint_options))
            },
            onHintClick = { button ->
                when (button) {
                    InputButton.X -> viewModel.openDialog(MoonlightDialog.ADD_PC)
                    InputButton.Y -> viewModel.openMenuAt(uiState.focusedIndex)
                    else -> Unit
                }
            }
        )
        NavBarClearanceSpacer()
    }

    MoonlightMenu(uiState = uiState, onSelect = viewModel::selectMenuItem, onDismiss = viewModel::dismissMenu)
    uiState.dialog?.let { dialog ->
        key(dialog) {
            MoonlightEntryDialog(
                dialog = dialog,
                initialText = uiState.dialogText,
                onDismiss = { viewModel.dismissDialog() },
                onSubmit = viewModel::submitDialog
            )
        }
    }
}

@Composable
private fun MoonlightHeader(onAddPc: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimens.spacingLg),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.moonlight_header_title),
            style = LocalArgosyType.current.screenTitle,
            color = LocalArgosyTheme.current.textPrimary
        )
        ActionButton(
            label = stringResource(R.string.moonlight_action_add_pc),
            icon = Icons.Default.Add,
            focused = false,
            onClick = onAddPc
        )
    }
}

@Composable
private fun MoonlightEmpty(hasClient: Boolean, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            if (hasClient) BusyIndicator(modifier = Modifier.size(Dimens.iconLg))
            Text(
                text = stringResource(if (hasClient) R.string.moonlight_searching else R.string.moonlight_client_missing),
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textSecondary
            )
        }
    }
}

@Composable
private fun MoonlightList(
    uiState: MoonlightUiState,
    onOpen: (Int) -> Unit,
    onMenu: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(uiState.focusedIndex) {
        listState.animateScrollToItemCentered(uiState.focusedIndex, reduced)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.listGap)
    ) {
        itemsIndexed(uiState.entries, key = { _, entry -> entry.key }) { index, entry ->
            OptionItem(
                label = entry.game ?: entry.hostName,
                subtext = if (entry.game == null) {
                    stringResource(
                        if (entry.hostUuid == uiState.wakingHostUuid) R.string.moonlight_status_waking else statusLabel(entry.status)
                    )
                } else {
                    stringResource(R.string.moonlight_game_subtitle, entry.hostName)
                },
                icon = if (entry.game == null) Icons.Default.Computer else Icons.Default.SportsEsports,
                isFocused = index == uiState.focusedIndex,
                onLongClick = { onMenu(index) },
                onClick = { onOpen(index) }
            )
        }
    }
}

@Composable
private fun MoonlightMenu(
    uiState: MoonlightUiState,
    onSelect: (MoonlightMenuItem) -> Unit,
    onDismiss: () -> Unit
) {
    val focusIndex = uiState.menuFocusIndex ?: return
    val entry = uiState.focusedEntry ?: return
    Modal(title = entry.game ?: entry.hostName, onDismiss = onDismiss) {
        uiState.menuItems.forEachIndexed { index, item ->
            OptionItem(
                label = stringResource(menuLabel(item, isGame = entry.game != null)),
                icon = menuIcon(item),
                isFocused = index == focusIndex,
                isDangerous = item == MoonlightMenuItem.REMOVE,
                onClick = { onSelect(item) }
            )
        }
    }
}

@Composable
private fun MoonlightEntryDialog(
    dialog: MoonlightDialog,
    initialText: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val (title, label, confirm) = when (dialog) {
        MoonlightDialog.ADD_PC -> Triple(
            R.string.moonlight_action_add_pc, R.string.moonlight_add_pc_label, R.string.moonlight_dialog_confirm
        )
        MoonlightDialog.ADD_GAME -> Triple(
            R.string.moonlight_menu_add_game, R.string.moonlight_add_game_label, R.string.moonlight_dialog_confirm
        )
        MoonlightDialog.HOME_ASSISTANT_URL -> Triple(
            R.string.moonlight_wake_url_title, R.string.moonlight_wake_url_label, R.string.moonlight_wake_next
        )
        MoonlightDialog.HOME_ASSISTANT_TOKEN -> Triple(
            R.string.moonlight_wake_token_title, R.string.moonlight_wake_token_label, R.string.moonlight_wake_next
        )
        MoonlightDialog.WAKE_ENTITY -> Triple(
            R.string.moonlight_wake_entity_title, R.string.moonlight_wake_entity_label, R.string.moonlight_wake_save
        )
    }
    CollectionNameDialog(
        title = stringResource(title),
        label = stringResource(label),
        confirmLabel = stringResource(confirm),
        initialName = initialText,
        gamepadInput = true,
        onDismiss = onDismiss,
        onSubmit = onSubmit
    )
}

private fun statusLabel(status: MoonlightHostStatus): Int = when (status) {
    MoonlightHostStatus.UNKNOWN -> R.string.moonlight_status_checking
    MoonlightHostStatus.OFFLINE -> R.string.moonlight_status_offline
    MoonlightHostStatus.ONLINE -> R.string.moonlight_status_online
    MoonlightHostStatus.STREAMING -> R.string.moonlight_status_streaming
}

private fun menuLabel(item: MoonlightMenuItem, isGame: Boolean): Int = when (item) {
    MoonlightMenuItem.OPEN -> if (isGame) R.string.moonlight_menu_play else R.string.moonlight_menu_open
    MoonlightMenuItem.WAKE -> R.string.moonlight_menu_wake
    MoonlightMenuItem.SET_UP_WAKE -> R.string.moonlight_menu_set_up_wake
    MoonlightMenuItem.PAIR -> R.string.moonlight_menu_pair
    MoonlightMenuItem.ADD_GAME -> R.string.moonlight_menu_add_game
    MoonlightMenuItem.REMOVE -> R.string.moonlight_menu_remove
}

private fun menuIcon(item: MoonlightMenuItem): ImageVector = when (item) {
    MoonlightMenuItem.OPEN -> Icons.Default.PlayArrow
    MoonlightMenuItem.WAKE -> Icons.Default.PowerSettingsNew
    MoonlightMenuItem.SET_UP_WAKE -> Icons.Default.Settings
    MoonlightMenuItem.PAIR -> Icons.Default.Link
    MoonlightMenuItem.ADD_GAME -> Icons.Default.Add
    MoonlightMenuItem.REMOVE -> Icons.Default.Delete
}
