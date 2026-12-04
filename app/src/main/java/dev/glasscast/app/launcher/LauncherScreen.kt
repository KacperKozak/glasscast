package dev.glasscast.app.launcher

import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.glasscast.app.core.AppRepository
import dev.glasscast.app.core.CastResult
import dev.glasscast.app.core.ClipboardStore
import dev.glasscast.app.core.CommandEngine
import dev.glasscast.app.core.FavoriteContact
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.SnippetStore
import dev.glasscast.app.core.SpecialDataRepository
import dev.glasscast.app.core.UpcomingEvent
import dev.glasscast.app.core.ai.AiSettingsStore
import dev.glasscast.app.core.icons.AppIconMapper
import dev.glasscast.app.core.icons.FavoritesStore
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.GestureSlotsStore
import dev.glasscast.app.core.icons.PhosphorCatalog
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.core.icons.SpecialDirectionType
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
    onOpenUrl: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val apps by appRepository.apps.collectAsState()
    val favoritePackages by favoritesStore.favorites.collectAsState()
    val overrides by iconMapper.overrides.collectAsState()
    val gridPreset by gestureSlotsStore.gridPreset.collectAsState()
    val slots by gestureSlotsStore.slots.collectAsState()
    val contacts by specialDataRepository.contacts.collectAsState()
    val upcomingEvents by specialDataRepository.events.collectAsState()
    val eventDots by specialDataRepository.eventDots.collectAsState()
    val clipboardItems by clipboardStore.items.collectAsState()
    val appsByPackage = remember(apps) { apps.distinctBy { it.packageName }.associateBy { it.packageName } }

    fun specialItemsFor(type: SpecialDirectionType): List<SpecialGestureItem> = when (type) {
        SpecialDirectionType.FAVORITE_CONTACTS -> when {
            !specialDataRepository.hasContactsPermission() -> listOf(
                SpecialGestureItem(
                    label = "Allow Contacts",
                    icon = specialDirectionIcon(type),
                    onTrigger = { onRequestSpecialPermission(type) },
                ),
            )
            contacts.isEmpty() -> listOf(
                SpecialGestureItem(
                    label = "No favorite contacts",
                    icon = specialDirectionIcon(type),
                    onTrigger = { onToast("Star contacts in Phone to see them here") },
                ),
            )
            else -> contacts.map { contact ->
                SpecialGestureItem(
                    label = contact.name,
                    badgeText = if (contact.photo == null) contact.initials else null,
                    bitmap = contact.photo,
                    icon = specialDirectionIcon(type),
                    onTrigger = { onOpenContact(contact) },
                )
            }
        }
        SpecialDirectionType.UPCOMING_EVENTS -> when {
            !specialDataRepository.hasCalendarPermission() -> listOf(
                SpecialGestureItem(
                    label = "Allow Calendar",
                    icon = specialDirectionIcon(type),
                    onTrigger = { onRequestSpecialPermission(type) },
                ),
            )
            upcomingEvents.isEmpty() -> listOf(
                SpecialGestureItem(
                    label = "No upcoming events",
                    icon = specialDirectionIcon(type),
                    onTrigger = { onToast("No upcoming calendar events") },
                ),
            )
            else -> upcomingEvents.map { event ->
                SpecialGestureItem(
                    label = event.detailLabel,
                    badgeText = event.badgeText,
                    icon = specialDirectionIcon(type),
                    onTrigger = { onOpenEvent(event) },
                )
            }
        }
        SpecialDirectionType.RECENT_CLIPBOARD -> {
            val recent = clipboardItems.take(5)
            if (recent.isEmpty()) {
                listOf(
                    SpecialGestureItem(
                        label = "Clipboard empty",
                        icon = specialDirectionIcon(type),
                        onTrigger = { onToast("Clipboard is empty") },
                    ),
                )
            } else {
                recent.mapIndexed { idx, item ->
                    val clean = item.text.trim().replace("\n", " ")
                    SpecialGestureItem(
                        label = clean.take(40),
                        badgeText = "#${idx + 1}",
                        icon = specialDirectionIcon(type),
                        onTrigger = {
                            clipboardStore.copyToSystem(item.text)
                            onToast("Copied: ${clean.take(24)}")
                        },
                    )
                }
            }
        }
    }
    val slotBounds = remember { mutableStateMapOf<Int, Rect>() }
    val homeLaunchSlots = remember { mutableMapOf<String, Int>() }
    fun iconFor(app: LaunchableApp): ImageVector = AppIconMapper.iconFor(app, overrides[app.packageName]).vector
    fun hasIconOverride(app: LaunchableApp): Boolean = app.packageName in overrides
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
    val searchProgress = remember { Animatable(0f).apply { updateBounds(0f, 1f) } }
    val notifyProgress = remember { Animatable(0f).apply { updateBounds(0f, 1f) } }
    val searchVisible by remember { derivedStateOf { searchProgress.value > 0.01f } }
    val scope = rememberCoroutineScope()
    var searchMotion by remember { mutableStateOf<Job?>(null) }
    var notifyMotion by remember { mutableStateOf<Job?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    val resultListState = rememberLazyListState()
    var resultListBounds by remember { mutableStateOf<ComposeRect?>(null) }
    var appDragging by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var optionsApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }
    var pendingDropApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var hideImeForDrag by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val modalOpen = settingsOpen || optionsApp != null || editingSlotIndex != null
    val overlayOpen = searchVisible || searchOpen || modalOpen
    val imeVisible = WindowInsets.isImeVisible
    var searchImeWasVisible by remember { mutableStateOf(false) }

    fun settleSearch(open: Boolean, initialVelocity: Float = 0f) {
        searchOpen = open
        searchMotion?.cancel()
        searchMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            searchProgress.animateTo(
                targetValue = if (open) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                initialVelocity = initialVelocity,
            )
        }
    }

    fun closeSearch(initialVelocity: Float = 0f) {
        settleSearch(open = false, initialVelocity = initialVelocity)
        hideImeForDrag = false
        query = ""
        focus.clearFocus()
        keyboard?.hide()
    }

    fun resetNotifyPull() {
        notifyMotion?.cancel()
        notifyMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            notifyProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    val blurCallback by rememberUpdatedState(onBlurProgressChanged)
    val blurForModal by rememberUpdatedState(modalOpen)
    var calendarBlur by remember { mutableStateOf(0f) }
    LaunchedEffect(searchProgress, notifyProgress) {
        snapshotFlow {
            if (blurForModal) 1f else maxOf(searchProgress.value, notifyProgress.value * 0.35f, calendarBlur)
        }.collect { blurCallback(it) }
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

    fun swipeMode(): SearchSwipe? = when {
        settingsOpen || optionsApp != null || editingSlotIndex != null || appDragging -> null
        searchOpen -> SearchSwipe.CLOSE
        else -> SearchSwipe.OPEN
    }
    val canSwipeDown by rememberUpdatedState<(Offset) -> Boolean> { start ->
        val inResults = resultListBounds?.contains(start) == true
        // Inside the reversed list, let a downward drag reveal earlier rows until its edge.
        !resultListState.canScrollForward || (!inResults && !resultListState.canScrollBackward)
    }
    val finishSwipe by rememberUpdatedState<(SearchSwipe, Float, Float, Float) -> Unit> { mode, progress, velocityY, progressVelocity ->
        fun velocityToward(open: Boolean) =
            if (open) progressVelocity.coerceIn(0f, 4f) else progressVelocity.coerceIn(-4f, 0f)

        when (mode) {
            SearchSwipe.OPEN -> {
                val open = when {
                    velocityY > 250f -> false
                    velocityY < -450f -> true
                    else -> progress > 0.38f
                }
                settleSearch(open, velocityToward(open))
            }
            SearchSwipe.CLOSE -> when {
                velocityY < -250f -> settleSearch(open = true, initialVelocity = velocityToward(true))
                velocityY > 450f || progress < 0.62f -> closeSearch(velocityToward(false))
                else -> settleSearch(open = true)
            }
        }
    }

    val expandNotificationsCallback by rememberUpdatedState(onExpandNotifications)

    Box(
        Modifier.fillMaxSize().pointerInput(searchProgress) {
            val dragRangePx = 260.dp.toPx()
            val notifyDragRangePx = 150.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val mode = swipeMode() ?: return@awaitEachGesture
                val pass = if (mode == SearchSwipe.CLOSE) PointerEventPass.Initial else PointerEventPass.Main
                if (pass == PointerEventPass.Main) awaitPointerEvent(pass)
                if (mode == SearchSwipe.CLOSE && !canSwipeDown(down.position)) return@awaitEachGesture

                val tracker = VelocityTracker()
                tracker.addPointerInputChange(down)
                var progress = searchProgress.value
                var notifyPull = notifyProgress.value
                var lastY = down.position.y
                var lastSampleTime = down.uptimeMillis
                var lastMotionTime = down.uptimeMillis
                var lastMotionVelocity = 0f
                var dragging = false
                var pullingNotifications = false
                var released = false
                try {
                    while (swipeMode() == mode) {
                        val event = awaitPointerEvent(pass)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break

                        if (!change.pressed) {
                            if (pullingNotifications) {
                                change.consume()
                                released = true
                                val velocityY = if (change.uptimeMillis - lastMotionTime <= 40L) {
                                    val estimate = tracker.calculateVelocity().y
                                    if (estimate * lastMotionVelocity > 0f) estimate else lastMotionVelocity
                                } else {
                                    0f
                                }
                                val shouldExpand = velocityY >= -250f && (
                                    notifyPull >= 0.55f || (velocityY > 550f && notifyPull >= 0.25f)
                                )
                                if (shouldExpand) expandNotificationsCallback()
                                resetNotifyPull()
                            } else if (dragging) {
                                change.consume()
                                released = true
                                val velocityY = if (change.uptimeMillis - lastMotionTime <= 40L) {
                                    val estimate = tracker.calculateVelocity().y
                                    if (estimate * lastMotionVelocity > 0f) estimate else lastMotionVelocity
                                } else {
                                    0f
                                }
                                finishSwipe(mode, progress, velocityY, -velocityY / dragRangePx)
                            }
                            break
                        }

                        val movementY = change.position.y - change.previousPosition.y
                        if (abs(movementY) >= 1f) {
                            // Fit the final direction so the earlier pull cannot outweigh a quick reversal.
                            if (movementY * lastMotionVelocity < 0f) {
                                tracker.resetTracking()
                                tracker.addPosition(lastSampleTime, change.previousPosition)
                            }
                            lastMotionVelocity = movementY * 1000f / (change.uptimeMillis - lastSampleTime).coerceAtLeast(8L)
                            lastMotionTime = change.uptimeMillis
                        }
                        tracker.addPointerInputChange(change)
                        lastSampleTime = change.uptimeMillis
                        if (!dragging && !pullingNotifications) {
                            val displacement = change.position - down.position
                            if (abs(displacement.x) > viewConfiguration.touchSlop &&
                                abs(displacement.x) > abs(displacement.y)
                            ) break
                            if (abs(displacement.y) > viewConfiguration.touchSlop) {
                                if (mode == SearchSwipe.OPEN && displacement.y > 0f) {
                                    notifyMotion?.cancel()
                                    notifyPull = notifyProgress.value
                                    pullingNotifications = true
                                    lastY += viewConfiguration.touchSlop
                                } else if ((displacement.y < 0f) != (mode == SearchSwipe.OPEN)) {
                                    break
                                } else {
                                    searchMotion?.cancel()
                                    progress = searchProgress.value
                                    dragging = true
                                    lastY += if (mode == SearchSwipe.OPEN) {
                                        -viewConfiguration.touchSlop
                                    } else {
                                        viewConfiguration.touchSlop
                                    }
                                }
                            }
                        }

                        if (pullingNotifications) {
                            change.consume()
                            notifyPull = (notifyPull + (change.position.y - lastY) / notifyDragRangePx).coerceIn(0f, 1f)
                            lastY = change.position.y
                            val next = notifyPull
                            notifyMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                notifyProgress.snapTo(next)
                            }
                        } else if (dragging) {
                            change.consume()
                            progress = (progress - (change.position.y - lastY) / dragRangePx).coerceIn(0f, 1f)
                            lastY = change.position.y
                            val next = progress
                            searchMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                searchProgress.snapTo(next)
                            }
                        } else if (pass == PointerEventPass.Initial) {
                            // A long-press app drag or text selection can claim the pointer first.
                            awaitPointerEvent(PointerEventPass.Final)
                            if (change.isConsumed) break
                        }
                    }
                } finally {
                    if (dragging && !released) settleSearch(open = mode == SearchSwipe.CLOSE)
                    if (pullingNotifications && !released) resetNotifyPull()
                }
            }
        },
    ) {
        // Stationary edge-to-edge vignette + Haze source so scaling Home during Search or Notification pull
        // never reveals un-vignetted border gaps at the screen edges.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(homeHaze)
                .background(
                    Brush.verticalGradient(
                        0f to dev.glasscast.app.ui.theme.GlassColors.GlassBase.copy(alpha = 0.66f),
                        0.36f to dev.glasscast.app.ui.theme.GlassColors.GlassBase.copy(alpha = 0.34f),
                        0.62f to dev.glasscast.app.ui.theme.GlassColors.GlassBase.copy(alpha = 0.22f),
                        1f to dev.glasscast.app.ui.theme.GlassColors.GlassBase.copy(alpha = 0.80f),
                    ),
                ),
        ) {
            LauncherHome(
                gridPreset = gridPreset,
                slots = slots,
                appsByPackage = appsByPackage,
                iconFor = ::iconFor,
                hasIconOverride = ::hasIconOverride,
                slotIconFor = ::slotIconFor,
                specialItemsFor = ::specialItemsFor,
                eventDots = eventDots,
                onRequestMonthDots = { start, end ->
                    scope.launch { specialDataRepository.ensureEventDotsForRange(start, end) }
                },
                onCalendarBlurChanged = { calendarBlur = it },
                onOpenCalendarDate = onOpenCalendarDate,
                editingSlotIndex = editingSlotIndex,
                onSelectEditSlot = { editingSlotIndex = it },
                onSwapSlots = { from, to -> gestureSlotsStore.swapSlots(from, to) },
                onSelectGridPreset = { preset ->
                    gestureSlotsStore.setGridPreset(preset)
                    editingSlotIndex?.let { cur ->
                        if (cur >= preset.slotCount) editingSlotIndex = preset.slotCount - 1
                    }
                },
                onDismissEdit = ::closeModal,
                inlineEditorContent = editingSlotIndex?.let { index ->
                    {
                        GestureSlotEditor(
                            slot = slots.getOrNull(index) ?: GestureSlot(index),
                            apps = appsByPackage.values.toList(),
                            appsByPackage = appsByPackage,
                            iconFor = ::iconFor,
                            slotIcon = slots.getOrNull(index)?.let(::slotIconFor),
                            hazeState = homeHaze,
                            pendingApp = pendingDropApp,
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
                            onDismiss = ::closeModal,
                        )
                    }
                },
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
                onOpenSearch = { settleSearch(open = true) },
                onOpenSettings = { settingsOpen = true },
                modifier = Modifier
                    .graphicsLayer {
                        val progress = searchProgress.value
                        val notify = notifyProgress.value
                        alpha = (1f - progress) * (1f - 0.12f * notify)
                        scaleX = 1f - 0.04f * progress - 0.045f * notify
                        scaleY = scaleX
                        translationY = notify * 18.dp.toPx()
                    }
                    .then(
                        if (searchVisible || settingsOpen || optionsApp != null) {
                            Modifier.clearAndSetSemantics { hideFromAccessibility() }
                        } else {
                            Modifier
                        },
                    ),
            )
        }

        if (searchOpen || searchVisible) {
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
                hasIconOverride = ::hasIconOverride,
                listState = resultListState,
                onResultListBounds = { resultListBounds = it },
                gridPreset = gridPreset,
                slots = slots,
                appsByPackage = appsByPackage,
                slotIconFor = ::slotIconFor,
                onAppOptions = ::showAppOptions,
                onStartAppDrag = {
                    hideImeForDrag = true
                    keyboard?.hide()
                },
                onAppDragChanged = { appDragging = it },
                onDropApp = ::dropAppInSlot,
                onClose = { closeSearch() },
                active = searchOpen && !modalOpen,
                hazeState = homeHaze,
                contentTranslationY = 44.dp * (1f - searchProgress.value),
                modifier = Modifier
                    .graphicsLayer { alpha = searchProgress.value }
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

private enum class SearchSwipe { OPEN, CLOSE }
