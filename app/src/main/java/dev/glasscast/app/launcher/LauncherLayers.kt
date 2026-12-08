package dev.glasscast.app.launcher

import android.graphics.Rect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.glasscast.app.core.CastResult
import dev.glasscast.app.core.ClipboardStore
import dev.glasscast.app.core.CommandEngine
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.SnippetStore
import dev.glasscast.app.core.icons.AppIconMapper
import dev.glasscast.app.core.icons.FavoritesStore
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.GestureSlotsStore
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.folderedit.FolderEditor
import dev.glasscast.app.launcher.folderedit.rememberFolderEditState
import dev.glasscast.app.launcher.state.LauncherController

/** How Home renders apps and folders; shared by Home, Search and the folder editor. */
internal class LauncherIcons(
    val iconFor: (LaunchableApp) -> ImageVector,
    val hasIconOverride: (LaunchableApp) -> Boolean,
    val slotIconFor: (GestureSlot) -> ImageVector?,
)

@Composable
internal fun LauncherSearchLayer(
    controller: LauncherController,
    apps: List<LaunchableApp>,
    clipboardStore: ClipboardStore,
    snippetStore: SnippetStore,
    currencyRates: dev.glasscast.app.core.CurrencyRates,
    gestureSlotsStore: GestureSlotsStore,
    appsByPackage: Map<String, LaunchableApp>,
    icons: LauncherIcons,
    listState: LazyListState,
    allAppsListState: LazyListState,
    onAllAppsOpenChange: (Boolean) -> Unit,
    onScrubberBounds: (ComposeRect?) -> Unit,
    onResultListBounds: (ComposeRect) -> Unit,
    onExecute: (CastResult, Rect?) -> Unit,
    onAppOptions: (LaunchableApp) -> Unit,
    onStartAppDrag: () -> Unit,
    onDropApp: (LaunchableApp, Int) -> Unit,
    onClose: () -> Unit,
    homeHaze: HazeState,
    searchHaze: HazeState,
) {
    val clips by clipboardStore.items.collectAsState()
    val snippets by snippetStore.snippets.collectAsState()
    val gridPreset by gestureSlotsStore.gridPreset.collectAsState()
    val slots by gestureSlotsStore.slots.collectAsState()
    val query = controller.query
    val rates by currencyRates.rates.collectAsState()
    // Currency maths in search: fetch rates once the query mentions something to convert.
    val wantsRates = query.any { it.isLetter() || it in "$€£¥" } && query.any { it.isDigit() }
    LaunchedEffect(wantsRates) { if (wantsRates) currencyRates.refreshIfStale() }
    val results = remember(query, apps, clips, snippets, rates) { CommandEngine.search(query, apps, clips, snippets, rates = rates) }
    val modalOpen = controller.modalOpen

    SearchOverlay(
        query = query,
        onQueryChange = { controller.query = it },
        results = results,
        onExecute = onExecute,
        iconFor = icons.iconFor,
        hasIconOverride = icons.hasIconOverride,
        listState = listState,
        onResultListBounds = onResultListBounds,
        gridPreset = gridPreset,
        slots = slots,
        appsByPackage = appsByPackage,
        slotIconFor = icons.slotIconFor,
        onAppOptions = onAppOptions,
        onStartAppDrag = onStartAppDrag,
        onAppDragChanged = { controller.appDragging = it },
        onDropApp = onDropApp,
        onClose = onClose,
        active = controller.isSearchOpen && !modalOpen,
        hazeState = homeHaze,
        apps = apps,
        allAppsOpen = controller.allAppsOpen,
        onAllAppsOpenChange = onAllAppsOpenChange,
        allAppsListState = allAppsListState,
        onScrubberBounds = onScrubberBounds,
        contentTranslationY = 44.dp * (1f - controller.searchProgress.value),
        modifier = Modifier
            .graphicsLayer { alpha = controller.searchProgress.value }
            .hazeSource(searchHaze)
            .then(if (modalOpen) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
    )
}

@Composable
internal fun LauncherFolderEditor(
    index: Int,
    slots: List<GestureSlot>,
    appsByPackage: Map<String, LaunchableApp>,
    icons: LauncherIcons,
    pendingApp: LaunchableApp?,
    gestureSlotsStore: GestureSlotsStore,
    hasSpecialPermission: (SpecialDirectionType) -> Boolean,
    onRequestSpecialPermission: (SpecialDirectionType) -> Unit,
    onDismiss: () -> Unit,
) {
    // One state per editor session: switching folders in the grid keeps the selected direction.
    val state = rememberFolderEditState()
    val slot = slots.getOrNull(index) ?: GestureSlot(index)
    val trayApps = remember(appsByPackage) { appsByPackage.values.sortedBy { it.label.lowercase() } }
    FolderEditor(
        slot = slot,
        apps = trayApps,
        appsByPackage = appsByPackage,
        iconFor = icons.iconFor,
        slotIcon = icons.slotIconFor(slot),
        pendingApp = pendingApp,
        store = gestureSlotsStore,
        hasSpecialPermission = hasSpecialPermission,
        onRequestSpecialPermission = onRequestSpecialPermission,
        onDismiss = onDismiss,
        state = state,
    )
}

@Composable
internal fun LauncherAppOptionsLayer(
    app: LaunchableApp,
    favoritesStore: FavoritesStore,
    iconMapper: AppIconMapper,
    onToast: (String) -> Unit,
    onClose: () -> Unit,
) {
    val favoritePackages by favoritesStore.favorites.collectAsState()
    val overrides by iconMapper.overrides.collectAsState()
    AppOptionsSheet(
        app = app,
        isFavorite = app.packageName in favoritePackages,
        selectedIcon = AppIconMapper.iconFor(app, overrides[app.packageName]),
        hasOverride = app.packageName in overrides,
        onToggleFavorite = {
            if (!favoritesStore.toggleFavorite(app.packageName)) onToast("Unpin a favorite to make room")
        },
        onChooseIcon = { icon ->
            iconMapper.setOverride(app.packageName, icon)
            onClose()
        },
        onDismiss = onClose,
    )
}

/** Home recedes (fade, scale, drop) under Search and the notification pull, and leaves a11y under overlays. */
internal fun Modifier.homeBehindOverlays(controller: LauncherController): Modifier =
    graphicsLayer {
        val progress = controller.searchProgress.value
        val notify = controller.notifyProgress.value
        alpha = (1f - progress) * (1f - 0.12f * notify)
        scaleX = 1f - 0.04f * progress - 0.045f * notify
        scaleY = scaleX
        translationY = notify * 18.dp.toPx()
    }.then(
        if (controller.searchVisible || controller.settingsVisible || controller.optionsApp != null) {
            Modifier.clearAndSetSemantics { hideFromAccessibility() }
        } else {
            Modifier
        },
    )

internal fun executeCastResult(
    result: CastResult,
    bounds: Rect?,
    clipboardStore: ClipboardStore,
    onToast: (String) -> Unit,
    onLaunchApp: (LaunchableApp, Rect?) -> Unit,
    onCloseSearch: () -> Unit,
    onSystemAction: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    fun copy(text: String, toast: String) {
        clipboardStore.copyToSystem(text)
        onToast(toast)
    }
    when (result) {
        is CastResult.Calculation -> copy(result.answer, "Copied ${result.answer}")
        is CastResult.AppMatch -> onLaunchApp(result.app, bounds)
        is CastResult.SnippetMatch -> copy(result.preview, "Copied ${result.snippet.keyword}")
        is CastResult.ClipboardMatch -> copy(result.item.text, "Copied to clipboard")
        is CastResult.SystemAction -> {
            onCloseSearch()
            if (result.id == CommandEngine.GLASSCAST_SETTINGS_ID) onOpenSettings() else onSystemAction(result.id)
        }
        is CastResult.WebSearch -> {
            onCloseSearch()
            onOpenUrl(result.url)
        }
    }
}
