package com.nendo.argosy.ui.screens.start

import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.coil.AppIconData
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
fun StartScreen(
    onOpen: (StartDestination) -> Unit,
    onDrawerToggle: () -> Unit,
    viewModel: StartViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is StartEvent.Open -> onOpen(event.destination)
                is StartEvent.Launch -> try {
                    context.startActivity(event.intent, event.options)
                } catch (error: RuntimeException) {
                    Log.e("StartScreen", "Failed to open app", error)
                    Toast.makeText(context, R.string.start_launch_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onDrawerToggle) { viewModel.createInputHandler(onDrawerToggle) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_START)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_START)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val menuInputHandler = remember(viewModel) { viewModel.createMenuInputHandler() }
    ModalInputEffect(active = uiState.menuFocusIndex != null, handler = menuInputHandler)
    val pickerInputHandler = remember(viewModel) { viewModel.createPickerInputHandler() }
    ModalInputEffect(active = uiState.picker != null, handler = pickerInputHandler)

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacingLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg, Alignment.CenterVertically)
        ) {
            DestinationRow(uiState = uiState, onActivate = { viewModel.activate(0, it) })
            Text(
                text = stringResource(R.string.start_apps_title),
                style = LocalArgosyType.current.sectionTitle,
                color = LocalArgosyTheme.current.textPrimary
            )
            AppRow(
                uiState = uiState,
                onActivate = { viewModel.activate(1, it) },
                onMenu = { viewModel.openMenuAt(1, it) }
            )
        }
        FooterHints(
            hints = buildList {
                add(InputButton.X to stringResource(R.string.start_add_app))
                if (uiState.focusedApp != null) add(InputButton.Y to stringResource(R.string.start_hint_options))
            },
            onHintClick = { button ->
                when (button) {
                    InputButton.X -> viewModel.openPicker()
                    InputButton.Y -> viewModel.openMenuAt(uiState.focus.row, uiState.focus.column)
                    else -> Unit
                }
            }
        )
        NavBarClearanceSpacer()
    }

    StartAppMenu(uiState = uiState, onSelect = viewModel::selectMenuItem, onDismiss = viewModel::dismissMenu)
    uiState.picker?.let { picker ->
        StartAppPicker(picker = picker, onPick = viewModel::pinFromPicker, onDismiss = viewModel::dismissPicker)
    }
}

@Composable
private fun DestinationRow(uiState: StartUiState, onActivate: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
    ) {
        StartDestination.entries.forEachIndexed { index, destination ->
            DestinationCard(
                destination = destination,
                isFocused = uiState.focus.row == 0 && uiState.focus.column == index,
                onClick = { onActivate(index) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DestinationCard(
    destination: StartDestination,
    isFocused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Column(
        modifier = modifier
            .height(ComponentDefaults.StartScreen.destinationHeightDp.dp)
            .clip(shape)
            .background(theme.surfaceRaised, shape)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.Tile, shape = shape)
            .clickableNoFocus(onClick = onClick)
            .padding(Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.Bottom)
    ) {
        Icon(
            imageVector = destination.icon,
            contentDescription = null,
            tint = if (isFocused) theme.accent else theme.textSecondary,
            modifier = Modifier.size(ComponentDefaults.StartScreen.destinationIconSizeDp.dp)
        )
        Text(
            text = stringResource(destination.titleRes),
            style = type.screenTitle,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(destination.subtitleRes),
            style = type.body,
            color = theme.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AppRow(uiState: StartUiState, onActivate: (Int) -> Unit, onMenu: (Int) -> Unit) {
    val tiles = uiState.rows[1]
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(uiState.focus) {
        if (uiState.focus.row == 1) listState.animateScrollToItemCentered(uiState.focus.column, reduced)
    }
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        itemsIndexed(tiles, key = { _, tile -> tile.key }) { index, tile ->
            AppTile(
                tile = tile,
                isFocused = uiState.focus.row == 1 && uiState.focus.column == index,
                onClick = { onActivate(index) },
                onLongClick = { onMenu(index) }
            )
        }
    }
}

@Composable
private fun AppTile(tile: StartTile, isFocused: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val iconSize = ComponentDefaults.AppsGrid.iconSizeDp.dp
    Column(
        modifier = Modifier
            .width(ComponentDefaults.StartScreen.appTileWidthDp.dp)
            .height(ComponentDefaults.AppsGrid.tileHeightDp.dp)
            .clip(shape)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = Dimens.spacingSm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.CenterVertically)
    ) {
        when (tile) {
            is StartTile.App -> AsyncImage(
                model = AppIconData(tile.packageName),
                contentDescription = null,
                modifier = Modifier.size(iconSize)
            )
            StartTile.Store -> AsyncImage(
                model = AppIconData(StartApps.STORE_PACKAGE),
                contentDescription = null,
                modifier = Modifier.size(iconSize)
            )
            else -> Box(
                modifier = Modifier
                    .size(iconSize)
                    .background(theme.surfaceRaised, RoundedCornerShape(Dimens.radiusControl)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null, tint = theme.textSecondary)
            }
        }
        Text(
            text = when (tile) {
                is StartTile.App -> tile.label
                StartTile.Store -> stringResource(R.string.start_store)
                else -> stringResource(R.string.start_add_app)
            },
            style = type.body.copy(fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal),
            color = if (isFocused) theme.textPrimary else theme.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StartAppMenu(uiState: StartUiState, onSelect: (StartAppMenuItem) -> Unit, onDismiss: () -> Unit) {
    val focusIndex = uiState.menuFocusIndex ?: return
    val app = uiState.focusedApp ?: return
    Modal(title = app.label, onDismiss = onDismiss) {
        StartAppMenuItem.entries.forEachIndexed { index, item ->
            OptionItem(
                label = stringResource(item.labelRes),
                icon = item.icon,
                isFocused = index == focusIndex,
                isDangerous = item == StartAppMenuItem.REMOVE,
                onClick = { onSelect(item) }
            )
        }
    }
}

@Composable
private fun StartAppPicker(picker: StartPicker, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(picker.focusIndex) {
        if (picker.focusIndex in picker.apps.indices) listState.animateScrollToItemCentered(picker.focusIndex, reduced)
    }
    Modal(title = stringResource(R.string.start_add_app), onDismiss = onDismiss) {
        if (picker.apps.isEmpty()) {
            Text(
                text = stringResource(R.string.start_picker_empty),
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textSecondary,
                modifier = Modifier.padding(Dimens.spacingMd)
            )
            return@Modal
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f, fill = false)) {
            itemsIndexed(picker.apps, key = { _, app -> app.packageName }) { index, app ->
                OptionItem(
                    label = app.label,
                    labelMaxLines = 1,
                    isFocused = index == picker.focusIndex,
                    leading = {
                        AsyncImage(
                            model = AppIconData(app.packageName),
                            contentDescription = null,
                            modifier = Modifier
                                .size(Dimens.iconLg)
                                .clip(RoundedCornerShape(Dimens.radiusSmall))
                        )
                    },
                    onClick = { onPick(index) }
                )
            }
        }
    }
}

private val StartTile.key: String
    get() = when (this) {
        is StartTile.App -> "app:$packageName"
        is StartTile.Destination -> "destination:${destination.name}"
        StartTile.AddApp -> "add"
        StartTile.Store -> "store"
    }

private val StartDestination.icon: ImageVector
    get() = when (this) {
        StartDestination.RETRO_GAMES -> Icons.Default.VideogameAsset
        StartDestination.STREAMING -> Icons.Default.Cast
        StartDestination.ANDROID_GAMES -> Icons.Default.Android
    }

@get:StringRes
private val StartDestination.titleRes: Int
    get() = when (this) {
        StartDestination.RETRO_GAMES -> R.string.start_retro_title
        StartDestination.STREAMING -> R.string.start_streaming_title
        StartDestination.ANDROID_GAMES -> R.string.start_android_title
    }

@get:StringRes
private val StartDestination.subtitleRes: Int
    get() = when (this) {
        StartDestination.RETRO_GAMES -> R.string.start_retro_subtitle
        StartDestination.STREAMING -> R.string.start_streaming_subtitle
        StartDestination.ANDROID_GAMES -> R.string.start_android_subtitle
    }

@get:StringRes
private val StartAppMenuItem.labelRes: Int
    get() = when (this) {
        StartAppMenuItem.OPEN -> R.string.start_menu_open
        StartAppMenuItem.MOVE_LEFT -> R.string.start_menu_move_left
        StartAppMenuItem.MOVE_RIGHT -> R.string.start_menu_move_right
        StartAppMenuItem.REMOVE -> R.string.start_menu_remove
    }

private val StartAppMenuItem.icon: ImageVector
    get() = when (this) {
        StartAppMenuItem.OPEN -> Icons.Default.PlayArrow
        StartAppMenuItem.MOVE_LEFT -> Icons.AutoMirrored.Filled.ArrowBack
        StartAppMenuItem.MOVE_RIGHT -> Icons.AutoMirrored.Filled.ArrowForward
        StartAppMenuItem.REMOVE -> Icons.Default.Delete
    }
