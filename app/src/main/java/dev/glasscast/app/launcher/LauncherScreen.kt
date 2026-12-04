package dev.glasscast.app.launcher

import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.glasscast.app.core.AppRepository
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
import dev.glasscast.app.core.icons.PhosphorCatalog
import dev.glasscast.app.core.icons.SlotDirection

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LauncherScreen(
    appRepository: AppRepository,
    clipboardStore: ClipboardStore,
    snippetStore: SnippetStore,
    aiSettingsStore: AiSettingsStore,
    iconMapper: AppIconMapper,
    favoritesStore: FavoritesStore,
    gestureSlotsStore: GestureSlotsStore,
    onUpdateIconBounds: (Map<String, Rect>) -> Unit,
    onLaunchApp: (LaunchableApp, Rect?) -> Boolean,
    onOverlayChanged: (Boolean) -> Unit,
    isImeEnabled: () -> Boolean,
    onOpenImeSettings: () -> Unit,
    onOpenImePicker: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val apps by appRepository.apps.collectAsState()
    val favoritePackages by favoritesStore.favorites.collectAsState()
    val overrides by iconMapper.overrides.collectAsState()
    val gridPreset by gestureSlotsStore.gridPreset.collectAsState()
    val slots by gestureSlotsStore.slots.collectAsState()
    val appsByPackage = remember(apps) { apps.distinctBy { it.packageName }.associateBy { it.packageName } }
    val slotBounds = remember { mutableStateMapOf<Int, Rect>() }
    val homeLaunchSlots = remember { mutableMapOf<String, Int>() }
    fun iconFor(app: LaunchableApp): ImageVector = AppIconMapper.iconFor(app, overrides[app.packageName]).vector
    fun slotIconFor(slot: GestureSlot): ImageVector? = slot.iconId?.let { PhosphorCatalog[it]?.vector }

    LaunchedEffect(apps) {
        if (apps.isNotEmpty()) gestureSlotsStore.seedIfEmpty(favoritesStore.favorites.value, apps)
    }
    val visibleBounds = slotBounds.toMap()
    fun publishIconBounds() {
        val boundsByPackage = mutableMapOf<String, Rect>()
        slots.take(gridPreset.slotCount).forEach { slot ->
            val bounds = visibleBounds[slot.index]?.takeUnless { it.isEmpty } ?: return@forEach
            slot.allPackages().forEach { pkg ->
                if (pkg !in boundsByPackage || homeLaunchSlots[pkg] == slot.index) boundsByPackage[pkg] = bounds
            }
        }
        onUpdateIconBounds(boundsByPackage)
    }
    SideEffect { publishIconBounds() }
    val homeHaze = rememberHazeState()
    val searchHaze = rememberHazeState()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var searchOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var optionsApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }
    var pendingDropApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var hideImeForDrag by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val homeAlpha by animateFloatAsState(
        targetValue = if (searchOpen) 0.01f else 1f,
        animationSpec = tween(190),
        label = "Home visibility",
    )
    val modalOpen = settingsOpen || optionsApp != null || editingSlotIndex != null
    val overlayOpen = searchOpen || modalOpen
    val imeVisible = WindowInsets.isImeVisible
    var searchImeWasVisible by remember { mutableStateOf(false) }

    fun closeSearch() {
        searchOpen = false
        hideImeForDrag = false
        query = ""
        focus.clearFocus()
        keyboard?.hide()
    }

    fun closeModal() {
        if (!searchOpen) {
            focus.clearFocus()
            keyboard?.hide()
        }
        optionsApp = null
        settingsOpen = false
        editingSlotIndex = null
        pendingDropApp = null
    }

    fun showAppOptions(app: LaunchableApp) {
        searchImeWasVisible = false
        focus.clearFocus()
        keyboard?.hide()
        optionsApp = app
    }

    fun dropAppInSlot(app: LaunchableApp, slotIndex: Int) {
        val slot = gestureSlotsStore.slots.value.getOrNull(slotIndex) ?: return
        closeSearch()
        if (slot.isEmpty) {
            gestureSlotsStore.assignApp(slotIndex, SlotDirection.CENTER, app.packageName)
            onToast("Added to Folder #${slotIndex + 1}")
        } else {
            pendingDropApp = app
            editingSlotIndex = slotIndex
        }
    }

    fun launchApp(app: LaunchableApp, bounds: Rect?) {
        if (onLaunchApp(app, bounds)) {
            closeSearch()
        } else {
            onToast("Could not launch ${app.label}")
        }
    }

    fun executeResult(result: CastResult, bounds: Rect?) {
        when (result) {
            is CastResult.Calculation -> {
                clipboardStore.copyToSystem(result.answer)
                onToast("Copied ${result.answer}")
            }
            is CastResult.AppMatch -> launchApp(result.app, bounds)
            is CastResult.SnippetMatch -> {
                clipboardStore.copyToSystem(result.preview)
                onToast("Copied ${result.snippet.keyword}")
            }
            is CastResult.ClipboardMatch -> {
                clipboardStore.copyToSystem(result.item.text)
                onToast("Copied to clipboard")
            }
            is CastResult.SystemAction -> {
                closeSearch()
                when (result.id) {
                    "ime_settings" -> onOpenImeSettings()
                    "ime_picker" -> onOpenImePicker()
                    "home_settings" -> onOpenHomeSettings()
                }
            }
            is CastResult.WebSearch -> {
                closeSearch()
                onOpenUrl(result.url)
            }
        }
    }

    SideEffect { onOverlayChanged(overlayOpen) }
    BackHandler(enabled = overlayOpen) {
        if (modalOpen) closeModal() else closeSearch()
    }
    LaunchedEffect(searchOpen, modalOpen, imeVisible, hideImeForDrag) {
        when {
            !searchOpen || modalOpen -> searchImeWasVisible = false
            hideImeForDrag -> {
                searchImeWasVisible = false
                if (!imeVisible) hideImeForDrag = false
            }
            imeVisible -> searchImeWasVisible = true
            searchImeWasVisible -> closeSearch()
        }
    }

    Box(Modifier.fillMaxSize()) {
        LauncherHome(
            gridPreset = gridPreset,
            slots = slots,
            appsByPackage = appsByPackage,
            iconFor = ::iconFor,
            slotIconFor = ::slotIconFor,
            onLaunch = { app, bounds ->
                val origin = slotBounds.entries.firstOrNull { it.value == bounds }?.key
                if (origin != null) {
                    homeLaunchSlots[app.packageName] = origin
                    publishIconBounds()
                }
                launchApp(app, bounds)
            },
            onEditSlot = { editingSlotIndex = it },
            onReportSlotBounds = { index, _, bounds -> slotBounds[index] = bounds },
            onOpenSearch = { searchOpen = true },
            onOpenSettings = { settingsOpen = true },
            modifier = Modifier
                // Keep recording the Home layer for Haze while fading its direct draw.
                .graphicsLayer { alpha = homeAlpha }
                .hazeSource(homeHaze)
                .then(
                    if (overlayOpen) Modifier.clearAndSetSemantics { hideFromAccessibility() }
                    else Modifier.onLauncherSwipe(up = true) { searchOpen = true },
                ),
        )

        AnimatedVisibility(
            visible = searchOpen,
            enter = fadeIn(tween(190)),
            exit = fadeOut(tween(140)),
        ) {
            val clips by clipboardStore.items.collectAsState()
            val snippets by snippetStore.snippets.collectAsState()
            val results = remember(query, apps, clips, snippets) {
                CommandEngine.search(query, apps, clips, snippets)
            }

            SearchOverlay(
                query = query,
                onQueryChange = { query = it },
                results = results,
                onExecute = ::executeResult,
                iconFor = ::iconFor,
                gridPreset = gridPreset,
                slots = slots,
                appsByPackage = appsByPackage,
                slotIconFor = ::slotIconFor,
                onAppOptions = ::showAppOptions,
                onStartAppDrag = {
                    hideImeForDrag = true
                    keyboard?.hide()
                },
                onDropApp = ::dropAppInSlot,
                onClose = ::closeSearch,
                active = searchOpen && !modalOpen,
                hazeState = homeHaze,
                modifier = Modifier
                    .hazeSource(searchHaze)
                    .then(
                        if (modalOpen) Modifier.clearAndSetSemantics { hideFromAccessibility() }
                        else Modifier,
                    ),
            )
        }

        if (settingsOpen) {
            val config by aiSettingsStore.config.collectAsState()
            AiProviderSettingsDialog(
                config = config,
                hazeState = homeHaze,
                keyboardEnabled = isImeEnabled(),
                gridPreset = gridPreset,
                onSelectGridPreset = gestureSlotsStore::setGridPreset,
                onOpenImeSettings = {
                    closeModal()
                    onOpenImeSettings()
                },
                onOpenImePicker = {
                    closeModal()
                    onOpenImePicker()
                },
                onOpenHomeSettings = {
                    closeModal()
                    onOpenHomeSettings()
                },
                onSave = {
                    aiSettingsStore.save(it)
                    closeModal()
                },
                onDismiss = ::closeModal,
            )
        }

        editingSlotIndex?.let { index ->
            GestureSlotEditor(
                slot = slots.getOrNull(index) ?: GestureSlot(index),
                apps = appsByPackage.values.toList(),
                appsByPackage = appsByPackage,
                iconFor = ::iconFor,
                slotIcon = slots.getOrNull(index)?.let(::slotIconFor),
                hazeState = homeHaze,
                pendingApp = pendingDropApp,
                onAssignApp = { direction, pkg -> gestureSlotsStore.assignApp(index, direction, pkg) },
                onMoveApp = { from, pkg, to -> gestureSlotsStore.moveApp(index, from, pkg, to) },
                onRemoveApp = { direction, pkg -> gestureSlotsStore.removeApp(index, direction, pkg) },
                onSetSlotIcon = { icon -> gestureSlotsStore.setSlotIcon(index, icon) },
                onClearSlot = { gestureSlotsStore.clearSlot(index) },
                onDismiss = ::closeModal,
            )
        }

        optionsApp?.let { app ->
            AppOptionsSheet(
                app = app,
                hazeState = if (searchOpen) searchHaze else homeHaze,
                isFavorite = app.packageName in favoritePackages,
                selectedIcon = AppIconMapper.iconFor(app, overrides[app.packageName]),
                hasOverride = app.packageName in overrides,
                onToggleFavorite = {
                    if (!favoritesStore.toggleFavorite(app.packageName)) {
                        onToast("Unpin a favorite to make room")
                    }
                },
                onChooseIcon = { icon ->
                    iconMapper.setOverride(app.packageName, icon)
                    closeModal()
                },
                onDismiss = ::closeModal,
            )
        }
    }
}
