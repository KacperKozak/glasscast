package dev.glasscast.app.launcher.state

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.ui.theme.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What Home is doing. Exactly one mode at a time; App Options can sit on top of Search. */
sealed interface HomeMode {
    data object Idle : HomeMode
    data object Search : HomeMode
    data object Settings : HomeMode
    data class FolderEdit(val slotIndex: Int, val pendingApp: LaunchableApp? = null) : HomeMode
    data class AppOptions(val app: LaunchableApp, val fromSearch: Boolean = false) : HomeMode
}

@Composable
fun rememberLauncherController(): LauncherController {
    val scope = rememberCoroutineScope()
    return remember(scope) { LauncherController(scope) }
}

/**
 * Owns Home's mode plus every progress/blur animation, so transitions settle on the shared
 * [Motion] springs instead of snapping. Focus and keyboard stay with the caller.
 */
@Stable
class LauncherController(private val scope: CoroutineScope) {
    var mode by mutableStateOf<HomeMode>(HomeMode.Idle)
        private set

    val searchProgress = boundedAnimatable()
    val notifyProgress = boundedAnimatable()
    val settingsProgress = boundedAnimatable()
    val editProgress = boundedAnimatable()
    val settingsBlur = boundedAnimatable()
    val editBlur = boundedAnimatable()
    val optionsBlur = boundedAnimatable()
    var calendarBlur by mutableFloatStateOf(0f)

    var appDragging by mutableStateOf(false)
    var hideImeForDrag by mutableStateOf(false)
    var query by mutableStateOf("")

    /** Search shows the full A–Z app list instead of results (only while the query is empty). */
    var allAppsOpen by mutableStateOf(false)

    /** Set once the finger that opened Settings lifts, so that touch cannot hit a Settings control. */
    var settingsInputReady by mutableStateOf(true)

    private var searchMotion: Job? = null
    private var notifyMotion: Job? = null

    val isIdle: Boolean get() = mode == HomeMode.Idle
    val isSearchOpen: Boolean
        get() = mode.let { it == HomeMode.Search || (it is HomeMode.AppOptions && it.fromSearch) }
    val isSettingsOpen: Boolean get() = mode == HomeMode.Settings
    val editingSlotIndex: Int? get() = (mode as? HomeMode.FolderEdit)?.slotIndex
    val pendingDropApp: LaunchableApp? get() = (mode as? HomeMode.FolderEdit)?.pendingApp
    val optionsApp: LaunchableApp? get() = (mode as? HomeMode.AppOptions)?.app
    val modalOpen: Boolean
        get() = mode.let { it == HomeMode.Settings || it is HomeMode.FolderEdit || it is HomeMode.AppOptions }
    val searchVisible: Boolean get() = searchProgress.value > 0.01f
    val overlayOpen: Boolean get() = searchVisible || isSearchOpen || modalOpen

    /** Keep Settings / Folder Edit composed until their exit animation finishes. */
    val settingsVisible: Boolean get() = settingsProgress.value > 0.01f || isSettingsOpen
    val editVisible: Boolean get() = editProgress.value > 0.01f || editingSlotIndex != null

    /** Last Folder Edit session, so the editor keeps its folder while it animates out. */
    private var lastFolderEdit by mutableStateOf<HomeMode.FolderEdit?>(null)

    /** Folder the inline editor shows: the edited one, or the last one while closing. */
    val shownEditSlotIndex: Int get() = editingSlotIndex ?: lastFolderEdit?.slotIndex ?: 0

    /** Pending Search drop the editor shows, held through the exit animation like [shownEditSlotIndex]. */
    val shownPendingApp: LaunchableApp?
        get() = if (mode is HomeMode.FolderEdit) pendingDropApp else lastFolderEdit?.pendingApp

    fun aggregatedBlur(): Float = maxOf(
        maxOf(searchProgress.value, notifyProgress.value * 0.35f, calendarBlur),
        maxOf(settingsBlur.value, editBlur.value * 0.6f, optionsBlur.value),
    )

    // --- Search -------------------------------------------------------------------------------

    fun settleSearch(open: Boolean, initialVelocity: Float = 0f) {
        val current = mode
        mode = when {
            open && current == HomeMode.Idle -> HomeMode.Search
            !open && current == HomeMode.Search -> HomeMode.Idle
            !open && current is HomeMode.AppOptions && current.fromSearch -> current.copy(fromSearch = false)
            else -> current
        }
        searchMotion?.cancel()
        searchMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            searchProgress.animateTo(
                targetValue = if (open) 1f else 0f,
                animationSpec = Motion.Settle,
                initialVelocity = initialVelocity,
            )
        }
    }

    /** Closes Search and drops its query; the caller also clears focus and hides the IME. */
    fun closeSearch(initialVelocity: Float = 0f) {
        settleSearch(open = false, initialVelocity = initialVelocity)
        hideImeForDrag = false
        query = ""
        allAppsOpen = false
    }

    /** Stops the settle animation so a drag can take over from the current value. */
    fun cancelSearchMotion() {
        searchMotion?.cancel()
    }

    fun snapSearch(value: Float) {
        searchMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) { searchProgress.snapTo(value) }
    }

    // --- Notification pull ------------------------------------------------------------------

    fun cancelNotifyMotion() {
        notifyMotion?.cancel()
    }

    fun snapNotify(value: Float) {
        notifyMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) { notifyProgress.snapTo(value) }
    }

    fun resetNotifyPull() {
        notifyMotion?.cancel()
        notifyMotion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            notifyProgress.animateTo(targetValue = 0f, animationSpec = Motion.Settle)
        }
    }

    // --- Modals -------------------------------------------------------------------------------

    /** [awaitFingerLift]: the opening touch is still down, so gate input until [settingsInputReady]. */
    fun openSettings(awaitFingerLift: Boolean = false) {
        settingsInputReady = !awaitFingerLift
        enterMode(HomeMode.Settings)
    }

    fun closeSettings() {
        if (isSettingsOpen) enterMode(HomeMode.Idle)
    }

    /** The finger that long-pressed Home into Settings has lifted; Settings may take input. */
    fun onLongPressFingerLifted() {
        settingsInputReady = true
    }

    /** Predictive back: Settings recedes a little with the gesture before committing. */
    fun previewSettingsBack(backProgress: Float) {
        if (!isSettingsOpen) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            settingsProgress.snapTo(1f - 0.22f * backProgress.coerceIn(0f, 1f))
        }
    }

    /** Predictive back was cancelled: settle Settings fully open again. */
    fun cancelSettingsBack() {
        if (!isSettingsOpen) return
        scope.launch { settingsProgress.animateTo(1f, Motion.Settle) }
    }

    fun openFolderEdit(slotIndex: Int, pendingApp: LaunchableApp? = null) {
        enterMode(HomeMode.FolderEdit(slotIndex, pendingApp))
    }

    fun selectEditSlot(slotIndex: Int) {
        val current = mode as? HomeMode.FolderEdit ?: return
        enterMode(current.copy(slotIndex = slotIndex))
    }

    fun closeFolderEdit() {
        if (mode is HomeMode.FolderEdit) enterMode(HomeMode.Idle)
    }

    fun openAppOptions(app: LaunchableApp) {
        enterMode(HomeMode.AppOptions(app, fromSearch = isSearchOpen))
    }

    /** Closes whichever modal is open, falling back to Search when App Options came from it. */
    fun closeModal() {
        val current = mode
        enterMode(if (current is HomeMode.AppOptions && current.fromSearch) HomeMode.Search else HomeMode.Idle)
    }

    private fun enterMode(next: HomeMode) {
        val previous = mode
        mode = next
        if (next is HomeMode.FolderEdit) lastFolderEdit = next
        animateFlag(previous == HomeMode.Settings, next == HomeMode.Settings, settingsProgress, settingsBlur)
        animateFlag(previous is HomeMode.FolderEdit, next is HomeMode.FolderEdit, editProgress, editBlur)
        animateFlag(previous is HomeMode.AppOptions, next is HomeMode.AppOptions, null, optionsBlur)
    }

    private fun animateFlag(
        was: Boolean,
        now: Boolean,
        progress: Animatable<Float, AnimationVector1D>?,
        blur: Animatable<Float, AnimationVector1D>,
    ) {
        if (was == now) return
        val target = if (now) 1f else 0f
        if (progress != null) scope.launch { progress.animateTo(target, Motion.Settle) }
        scope.launch { blur.animateTo(target, Motion.Blur) }
    }

    private fun boundedAnimatable() = Animatable(0f).apply { updateBounds(0f, 1f) }
}
