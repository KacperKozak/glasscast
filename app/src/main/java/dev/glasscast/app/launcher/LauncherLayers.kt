package dev.glasscast.app.launcher

import android.graphics.Rect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import dev.glasscast.app.core.ai.AiSettingsStore
import dev.glasscast.app.core.icons.AppIconMapper
import dev.glasscast.app.core.icons.FavoritesStore
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.GestureSlotsStore
import dev.glasscast.app.core.icons.SpecialDirectionType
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
    gestureSlotsStore: GestureSlotsStore,
    appsByPackage: Map<String, LaunchableApp>,
    icons: LauncherIcons,
    listState: LazyListState,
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
    val results = remember(query, apps, clips, snippets) { CommandEngine.search(query, apps, clips, snippets) }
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
    hazeState: HazeState,
    onRequestSpecialPermission: (SpecialDirectionType) -> Unit,
    onDismiss: () -> Unit,
) {
    val slot = slots.getOrNull(index)
    GestureSlotEditor(
        slot = slot ?: GestureSlot(index),
        apps = appsByPackage.values.toList(),
        appsByPackage = appsByPackage,
        iconFor = icons.iconFor,
        slotIcon = slot?.let(icons.slotIconFor),
        hazeState = hazeState,
        pendingApp = pendingApp,
        onAssignApp = { direction, pkg -> gestureSlotsStore.assignApp(index, direction, pkg) },
        onAssignSpecial = { direction, special ->
            gestureSlotsStore.assignSpecial(index, direction, special)
            onRequestSpecialPermission(special)
        },
        onMoveApp = { from, pkg, to -> gestureSlotsStore.moveApp(index, from, pkg, to) },
        onRemoveApp = { direction, pkg -> gestureSlotsStore.removeApp(index, direction, pkg) },
        onClearDirection = { direction -> gestureSlotsStore.clearDirection(index, direction) },
        onSetSlotIcon = { icon -> gestureSlotsStore.setSlotIcon(index, icon) },
        onClearSlot = { gestureSlotsStore.clearSlot(index) },
        onDismiss = onDismiss,
    )
}

/** Settings, kept composed while [LauncherController.settingsProgress] settles to 0 so the exit fades. */
@Composable
internal fun LauncherSettingsLayer(
    controller: LauncherController,
    aiSettingsStore: AiSettingsStore,
    gestureSlotsStore: GestureSlotsStore,
    hazeState: HazeState,
    keyboardEnabled: Boolean,
    onClose: () -> Unit,
    onOpenImeSettings: () -> Unit,
    onOpenImePicker: () -> Unit,
    onOpenHomeSettings: () -> Unit,
) {
    val config by aiSettingsStore.config.collectAsState()
    val gridPreset by gestureSlotsStore.gridPreset.collectAsState()
    fun closeThen(action: () -> Unit): () -> Unit = {
        onClose()
        action()
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = controller.settingsProgress.value }
            .blockInputUnless { controller.isSettingsOpen },
    ) {
        AiProviderSettingsDialog(
            config = config,
            hazeState = hazeState,
            keyboardEnabled = keyboardEnabled,
            gridPreset = gridPreset,
            onSelectGridPreset = gestureSlotsStore::setGridPreset,
            onOpenImeSettings = closeThen(onOpenImeSettings),
            onOpenImePicker = closeThen(onOpenImePicker),
            onOpenHomeSettings = closeThen(onOpenHomeSettings),
            onSave = {
                aiSettingsStore.save(it)
                onClose()
            },
            onDismiss = onClose,
        )
    }
}

@Composable
internal fun LauncherAppOptionsLayer(
    app: LaunchableApp,
    hazeState: HazeState,
    favoritesStore: FavoritesStore,
    iconMapper: AppIconMapper,
    onToast: (String) -> Unit,
    onClose: () -> Unit,
) {
    val favoritePackages by favoritesStore.favorites.collectAsState()
    val overrides by iconMapper.overrides.collectAsState()
    AppOptionsSheet(
        app = app,
        hazeState = hazeState,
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
            onSystemAction(result.id)
        }
        is CastResult.WebSearch -> {
            onCloseSearch()
            onOpenUrl(result.url)
        }
    }
}

/** Swallows touches for this subtree while [enabled] is false (e.g. during an exit animation). */
private fun Modifier.blockInputUnless(enabled: () -> Boolean): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (!enabled()) event.changes.forEach { it.consume() }
        }
    }
}
