package dev.glasscast.app.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.glasscast.app.core.SystemSettingsCatalog
import dev.glasscast.app.core.AppRepository
import dev.glasscast.app.core.CastResult
import dev.glasscast.app.core.ClipboardStore
import dev.glasscast.app.core.FavoriteContact
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.SnippetStore
import dev.glasscast.app.core.SpecialDataRepository
import dev.glasscast.app.core.UpcomingEvent
import dev.glasscast.app.core.ai.AiSettingsStore
import dev.glasscast.app.core.icons.AppIconMapper
import dev.glasscast.app.core.icons.FavoritesStore
import dev.glasscast.app.core.icons.GestureSlotsStore
import dev.glasscast.app.core.icons.PhosphorCatalog
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.core.settings.AppearanceStore
import dev.glasscast.app.launcher.gestures.homeGestures
import dev.glasscast.app.launcher.home.LauncherHome
import dev.glasscast.app.launcher.home.LauncherWallpaperLayer
import dev.glasscast.app.launcher.home.WallpaperTouchState
import dev.glasscast.app.launcher.home.observeWallpaperTouch
import dev.glasscast.app.launcher.settings.SettingsCanvas
import dev.glasscast.app.launcher.special.rememberSpecialItemsSource
import dev.glasscast.app.launcher.special.specialItemsFor
import dev.glasscast.app.launcher.state.HomeIconBounds
import dev.glasscast.app.launcher.state.OccupiedRegions
import dev.glasscast.app.launcher.state.rememberLauncherController
import dev.glasscast.app.ui.theme.GlassColors
import java.time.LocalDate
import kotlinx.coroutines.launch

// Stationary edge-to-edge vignette so scaling Home during Search or Notification pull never reveals
// un-vignetted border gaps at the screen edges.
private val HomeVignette = Brush.verticalGradient(
    0f to GlassColors.GlassBase.copy(alpha = 0.66f),
    0.36f to GlassColors.GlassBase.copy(alpha = 0.34f),
    0.62f to GlassColors.GlassBase.copy(alpha = 0.22f),
    1f to GlassColors.GlassBase.copy(alpha = 0.80f),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LauncherScreen(
    appRepository: AppRepository,
    clipboardStore: ClipboardStore,
    snippetStore: SnippetStore,
    currencyRates: dev.glasscast.app.core.CurrencyRates,
    aiSettingsStore: AiSettingsStore,
    appearanceStore: AppearanceStore,
    iconMapper: AppIconMapper,
    favoritesStore: FavoritesStore,
    gestureSlotsStore: GestureSlotsStore,
    specialDataRepository: SpecialDataRepository,
    onRequestSpecialPermission: (SpecialDirectionType) -> Unit,
    onOpenContact: (FavoriteContact) -> Unit,
    onOpenEvent: (UpcomingEvent) -> Unit,
    onOpenCalendarDate: (LocalDate) -> Unit,
    onUpdateIconBounds: (Map<String, Rect>) -> Unit,
    onLaunchApp: (LaunchableApp, Rect?) -> Boolean,
    onBlurProgressChanged: (Float) -> Unit,
    onExpandNotifications: () -> Unit,
    isImeEnabled: () -> Boolean,
    onOpenImeSettings: () -> Unit,
    onOpenImePicker: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onOpenWallpaperPicker: () -> Unit,
    crossWindowBlur: Boolean,
    onOpenUrl: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val apps by appRepository.apps.collectAsState()
    val overrides by iconMapper.overrides.collectAsState()
    val gridPreset by gestureSlotsStore.gridPreset.collectAsState()
    val slots by gestureSlotsStore.slots.collectAsState()
    val eventDots by specialDataRepository.eventDots.collectAsState()
    val customWallpaperEnabled by appearanceStore.wallpaperEnabled.collectAsState()
    val wallpaperTouch = remember { WallpaperTouchState() }
    val appsByPackage = remember(apps) { apps.distinctBy { it.packageName }.associateBy { it.packageName } }
    val specialSource = rememberSpecialItemsSource(
        specialDataRepository, clipboardStore, onRequestSpecialPermission, onOpenContact, onOpenEvent, onToast,
    )
    val icons = LauncherIcons(
        iconFor = { AppIconMapper.iconFor(it, overrides[it.packageName]).vector },
        hasIconOverride = { it.packageName in overrides },
        slotIconFor = { slot -> slot.iconId?.let { PhosphorCatalog[it]?.vector } },
    )

    LaunchedEffect(apps) {
        if (apps.isNotEmpty()) gestureSlotsStore.seedIfEmpty(favoritesStore.favorites.value, apps)
    }
    val iconBounds = remember { HomeIconBounds() }
    val visibleBounds = iconBounds.snapshot()
    fun publishIconBounds() = onUpdateIconBounds(iconBounds.byPackage(visibleBounds, slots, gridPreset.slotCount))
    SideEffect { publishIconBounds() }

    val homeHaze = rememberHazeState()
    val searchHaze = rememberHazeState()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val controller = rememberLauncherController()
    val occupiedRegions = remember { OccupiedRegions() }
    val resultListState = rememberLazyListState()
    val allAppsListState = rememberLazyListState()
    var resultListBounds by remember { mutableStateOf<ComposeRect?>(null) }
    var scrubberBounds by remember { mutableStateOf<ComposeRect?>(null) }
    val imeVisible = WindowInsets.isImeVisible
    var searchImeWasVisible by remember { mutableStateOf(false) }

    val blurCallback by rememberUpdatedState(onBlurProgressChanged)
    LaunchedEffect(controller) {
        snapshotFlow { controller.aggregatedBlur() }.collect { blurCallback(it) }
    }

    fun hideKeyboard() {
        focus.clearFocus()
        keyboard?.hide()
    }

    fun closeSearch(initialVelocity: Float = 0f) {
        controller.closeSearch(initialVelocity)
        hideKeyboard()
    }

    fun closeModal() {
        if (!controller.isSearchOpen) hideKeyboard()
        controller.closeModal()
    }

    fun showAppOptions(app: LaunchableApp) {
        searchImeWasVisible = false
        hideKeyboard()
        controller.openAppOptions(app)
    }

    fun dropAppInSlot(app: LaunchableApp, slotIndex: Int) {
        val slot = gestureSlotsStore.slots.value.getOrNull(slotIndex) ?: return
        closeSearch()
        if (slot.isEmpty) {
            gestureSlotsStore.assignApp(slotIndex, SlotDirection.CENTER, app.packageName)
            onToast("Added to Folder #${slotIndex + 1}")
        } else {
            controller.openFolderEdit(slotIndex, pendingApp = app)
        }
    }

    fun launchApp(app: LaunchableApp, bounds: Rect?) {
        if (onLaunchApp(app, bounds)) closeSearch() else onToast("Could not launch ${app.label}")
    }

    fun executeResult(result: CastResult, bounds: Rect?) = executeCastResult(
        result, bounds, clipboardStore, onToast, ::launchApp, onCloseSearch = { closeSearch() },
        onSystemAction = { id ->
            when (id) {
                "ime_settings" -> onOpenImeSettings()
                "ime_picker" -> onOpenImePicker()
                "home_settings" -> onOpenHomeSettings()
                else -> if (id.startsWith(SystemSettingsCatalog.ID_PREFIX)) {
                    openSystemSettings(context, id.removePrefix(SystemSettingsCatalog.ID_PREFIX), onToast)
                }
            }
        },
        onOpenSettings = { controller.openSettings() },
        onOpenUrl = onOpenUrl,
    )

    BackHandler(enabled = controller.overlayOpen) {
        if (controller.modalOpen) closeModal() else closeSearch()
    }
    val searchOpen = controller.isSearchOpen
    val modalOpen = controller.modalOpen
    LaunchedEffect(searchOpen, modalOpen, imeVisible, controller.hideImeForDrag) {
        when {
            !searchOpen || modalOpen -> searchImeWasVisible = false
            controller.hideImeForDrag -> {
                searchImeWasVisible = false
                if (!imeVisible) controller.hideImeForDrag = false
            }
            imeVisible -> searchImeWasVisible = true
            searchImeWasVisible -> closeSearch()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .homeGestures(
                controller = controller,
                occupiedRegions = occupiedRegions,
                canSwipeDown = { start ->
                    val inResults = resultListBounds?.contains(start) == true
                    if (controller.allAppsOpen && controller.query.isEmpty()) {
                        // The A–Z rail owns vertical drags; the list scrolls down until it reaches the top.
                        scrubberBounds?.contains(start) != true &&
                            (!inResults || !allAppsListState.canScrollBackward)
                    } else {
                        // Inside the reversed list, let a downward drag reveal earlier rows until its edge.
                        !resultListState.canScrollForward || (!inResults && !resultListState.canScrollBackward)
                    }
                },
                onCloseSearch = ::closeSearch,
                onExpandNotifications = onExpandNotifications,
                onEmptySpaceLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    controller.openSettings(awaitFingerLift = true)
                },
                onLongPressFingerLifted = controller::onLongPressFingerLifted,
            )
            .observeWallpaperTouch(enabled = customWallpaperEnabled, state = wallpaperTouch),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (controller.searchVisible || controller.isSearchOpen) Modifier.hazeSource(homeHaze) else Modifier)
                .then(if (controller.isIdle) Modifier.openSettingsAction(controller::openSettings) else Modifier),
        ) {
            if (customWallpaperEnabled) {
                LauncherWallpaperLayer(
                    appearanceStore = appearanceStore,
                    touchState = wallpaperTouch,
                    blurProgress = { controller.aggregatedBlur() },
                    pauseAnimation = controller.isSettingsOpen,
                )
            }
            Box(Modifier.fillMaxSize().background(HomeVignette))
            LauncherHome(
                gridPreset = gridPreset,
                slots = slots,
                appsByPackage = appsByPackage,
                iconFor = icons.iconFor,
                hasIconOverride = icons.hasIconOverride,
                slotIconFor = icons.slotIconFor,
                specialItemsFor = { specialItemsFor(it, specialSource) },
                eventDots = eventDots,
                onRequestMonthDots = { start, end ->
                    scope.launch { specialDataRepository.ensureEventDotsForRange(start, end) }
                },
                onCalendarBlurChanged = { controller.calendarBlur = it },
                onOpenCalendarDate = onOpenCalendarDate,
                editingSlotIndex = controller.editingSlotIndex,
                onSelectEditSlot = controller::selectEditSlot,
                onSwapSlots = gestureSlotsStore::swapSlots,
                onSelectGridPreset = { preset ->
                    gestureSlotsStore.setGridPreset(preset)
                    controller.editingSlotIndex?.let { cur ->
                        if (cur >= preset.slotCount) controller.selectEditSlot(preset.slotCount - 1)
                    }
                },
                onDismissEdit = ::closeModal,
                editVisible = controller.editVisible,
                inlineEditorContent = {
                    LauncherFolderEditor(
                        index = controller.shownEditSlotIndex,
                        slots = slots,
                        appsByPackage = appsByPackage,
                        icons = icons,
                        pendingApp = controller.shownPendingApp,
                        gestureSlotsStore = gestureSlotsStore,
                        hasSpecialPermission = { type ->
                            when (type) {
                                SpecialDirectionType.FAVORITE_CONTACTS -> specialDataRepository.hasContactsPermission()
                                SpecialDirectionType.UPCOMING_EVENTS -> specialDataRepository.hasCalendarPermission()
                                SpecialDirectionType.RECENT_CLIPBOARD -> true
                            }
                        },
                        onRequestSpecialPermission = onRequestSpecialPermission,
                        onDismiss = ::closeModal,
                    )
                },
                onLaunch = { app, bounds ->
                    if (iconBounds.noteLaunch(app.packageName, bounds)) publishIconBounds()
                    launchApp(app, bounds)
                },
                onEditSlot = { controller.openFolderEdit(it) },
                onReportSlotBounds = { index, _, bounds -> iconBounds.report(index, bounds) },
                onOpenSearch = { controller.settleSearch(open = true) },
                settingsProgress = { controller.settingsProgress.value },
                editProgress = { controller.editProgress.value },
                occupiedRegions = occupiedRegions,
                modifier = Modifier.homeBehindOverlays(controller),
            )
        }

        if (searchOpen || controller.searchVisible) {
            LauncherSearchLayer(
                controller = controller,
                apps = apps,
                clipboardStore = clipboardStore,
                snippetStore = snippetStore,
                currencyRates = currencyRates,
                gestureSlotsStore = gestureSlotsStore,
                appsByPackage = appsByPackage,
                icons = icons,
                listState = resultListState,
                allAppsListState = allAppsListState,
                onScrubberBounds = { scrubberBounds = it },
                onAllAppsOpenChange = { open ->
                    controller.allAppsOpen = open
                    if (open) {
                        controller.query = ""
                        scope.launch { allAppsListState.scrollToItem(0) }
                        // Give the list the whole screen; hiding the IME must not close Search.
                        controller.hideImeForDrag = true
                        hideKeyboard()
                    }
                },
                onResultListBounds = { resultListBounds = it },
                onExecute = ::executeResult,
                onAppOptions = ::showAppOptions,
                onStartAppDrag = {
                    controller.hideImeForDrag = true
                    keyboard?.hide()
                },
                onDropApp = ::dropAppInSlot,
                onClose = { closeSearch() },
                homeHaze = homeHaze,
                searchHaze = searchHaze,
            )
        }

        if (controller.settingsVisible) {
            SettingsCanvas(
                controller = controller,
                aiSettingsStore = aiSettingsStore,
                appearanceStore = appearanceStore,
                gestureSlotsStore = gestureSlotsStore,
                crossWindowBlur = crossWindowBlur,
                isKeyboardEnabled = isImeEnabled,
                hasContactsPermission = specialDataRepository::hasContactsPermission,
                hasCalendarPermission = specialDataRepository::hasCalendarPermission,
                onRequestPermission = onRequestSpecialPermission,
                onEditFolders = {
                    hideKeyboard()
                    controller.openFolderEdit(0)
                },
                onOpenWallpaper = onOpenWallpaperPicker,
                onOpenHomeSettings = onOpenHomeSettings,
                onOpenImePicker = onOpenImePicker,
                onOpenImeSettings = onOpenImeSettings,
                onClose = ::closeModal,
            )
        }

        controller.optionsApp?.let { app ->
            LauncherAppOptionsLayer(
                app = app,
                favoritesStore = favoritesStore,
                iconMapper = iconMapper,
                onToast = onToast,
                onClose = ::closeModal,
            )
        }
    }
}

/**
 * Long-press on empty Home space has no TalkBack equivalent, so Home's root exposes it as a custom
 * action; the description makes that root a focusable stop where the action can be reached.
 */
private fun Modifier.openSettingsAction(openSettings: () -> Unit): Modifier = semantics {
    contentDescription = "Home screen"
    customActions = listOf(
        CustomAccessibilityAction("Open settings") {
            openSettings()
            true
        },
    )
}

/** Opens an Android Settings page by action; ROMs missing a hidden page fall back to main Settings. */
private fun openSystemSettings(context: Context, action: String, onToast: (String) -> Unit) {
    fun start(a: String) = runCatching {
        context.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!start(action) && !start(Settings.ACTION_SETTINGS)) onToast("Could not open Settings")
}
