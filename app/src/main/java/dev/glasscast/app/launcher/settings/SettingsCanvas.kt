package dev.glasscast.app.launcher.settings

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.X
import dev.glasscast.app.core.ai.AiSettingsStore
import dev.glasscast.app.core.icons.GestureSlotsStore
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.core.settings.AppearanceStore
import dev.glasscast.app.launcher.state.LauncherController
import dev.glasscast.app.ui.theme.GhostIconButton
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassColors.GlassBase
import dev.glasscast.app.ui.theme.HairlineDivider
import dev.glasscast.app.ui.theme.displayEditorial
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private const val SectionCount = 5
private val PullToCloseThreshold = 96.dp

/**
 * Full-screen, cardless Settings drawn straight over the blurred wallpaper. Everything is driven by
 * [LauncherController.settingsProgress] in the draw phase, so opening and closing never relayout.
 */
@Composable
internal fun SettingsCanvas(
    controller: LauncherController,
    aiSettingsStore: AiSettingsStore,
    appearanceStore: AppearanceStore,
    gestureSlotsStore: GestureSlotsStore,
    crossWindowBlur: Boolean,
    isKeyboardEnabled: () -> Boolean,
    hasContactsPermission: () -> Boolean,
    hasCalendarPermission: () -> Boolean,
    onRequestPermission: (SpecialDirectionType) -> Unit,
    onEditFolders: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onOpenImePicker: () -> Unit,
    onOpenImeSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val tint by appearanceStore.tint.collectAsState()
    val gridPreset by gestureSlotsStore.gridPreset.collectAsState()
    val state = rememberSettingsState(aiSettingsStore)
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val pull = remember { mutableFloatStateOf(0f) }
    var backPreview by remember { mutableStateOf(false) }

    // System screens (IME, permissions, default Home) change these while we are paused.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose { }
    }
    val keyboardEnabled = remember(resumes) { isKeyboardEnabled() }
    val contactsAllowed = remember(resumes) { hasContactsPermission() }
    val calendarAllowed = remember(resumes) { hasCalendarPermission() }

    val close by rememberUpdatedState {
        state.flush()
        onClose()
    }

    PredictiveBackHandler(enabled = controller.isSettingsOpen) { events ->
        backPreview = true
        try {
            events.collect { controller.previewSettingsBack(it.progress) }
            close()
        } catch (e: CancellationException) {
            controller.cancelSettingsBack()
            throw e
        } finally {
            backPreview = false
        }
    }

    val scrimAlpha = if (crossWindowBlur) 0.28f else 0.62f
    fun closing() = !controller.isSettingsOpen || backPreview
    val pullConnection = rememberPullToClose(
        scrollState = scrollState,
        pull = pull,
        thresholdPx = with(density) { PullToCloseThreshold.toPx() },
        enabled = { controller.isSettingsOpen },
        onClose = { close() },
    )

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(GlassBase.copy(alpha = scrimAlpha * controller.settingsProgress.value)) }
            .blockInputUnless {
                controller.isSettingsOpen && controller.settingsInputReady && controller.settingsProgress.value > 0.9f
            }
            .semantics { paneTitle = "Settings" },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .graphicsLayer { translationY = pull.floatValue * 0.5f }
                .nestedScroll(pullConnection)
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = 40.dp),
        ) {
            Text(
                "Settings",
                style = MaterialTheme.typography.displayEditorial,
                color = GlassColors.TextPrimary,
                modifier = Modifier
                    .padding(start = SettingsInset, end = 72.dp, top = 64.dp)
                    .graphicsLayer {
                        reveal(controller.settingsProgress.value, closing(), 0.25f, 0.75f, 28.dp.toPx())
                    },
            )
            Spacer(Modifier.height(36.dp))
            repeat(SectionCount) { index ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val start = 0.35f + 0.06f * index
                            // Clamp so the last sections still reach full opacity at progress 1.
                            val end = minOf(0.85f + 0.06f * index, 1f)
                            reveal(controller.settingsProgress.value, closing(), start, end, 20.dp.toPx())
                        },
                ) {
                    if (index > 0) {
                        HairlineDivider(inset = SettingsInset)
                        Spacer(Modifier.height(24.dp))
                    }
                    when (index) {
                        0 -> AppearanceSection(
                            selected = tint,
                            onSelect = appearanceStore::setTint,
                            appearanceStore = appearanceStore,
                            isActive = controller.isSettingsOpen,
                        )
                        1 -> HomeSection(
                            gridPreset = gridPreset,
                            onSelectGrid = gestureSlotsStore::setGridPreset,
                            onEditFolders = {
                                state.flush()
                                onEditFolders()
                            },
                            onOpenWallpaper = onOpenWallpaper,
                            onOpenDefaultLauncher = onOpenHomeSettings,
                        )
                        2 -> KeyboardSection(keyboardEnabled, onOpenImePicker, onOpenImeSettings)
                        3 -> AiProviderSection(state)
                        else -> PermissionsSection(
                            contactsAllowed = contactsAllowed,
                            calendarAllowed = calendarAllowed,
                            onAllowContacts = { onRequestPermission(SpecialDirectionType.FAVORITE_CONTACTS) },
                            onAllowCalendar = { onRequestPermission(SpecialDirectionType.UPCOMING_EVENTS) },
                        )
                    }
                    if (index < SectionCount - 1) Spacer(Modifier.height(24.dp))
                }
            }
        }
        GhostIconButton(
            icon = PhosphorIcons.Regular.X,
            contentDescription = "Close settings",
            onClick = { close() },
            iconSize = 20.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = 12.dp, top = 10.dp)
                .graphicsLayer {
                    reveal(controller.settingsProgress.value, closing(), 0.25f, 0.75f, 0f)
                },
        )
    }
}

/**
 * Opening: each element fades and rises over its own [start]..[end] window of [progress].
 * Closing (or previewing a back gesture): everything fades together, faster, without moving.
 */
private fun GraphicsLayerScope.reveal(progress: Float, closing: Boolean, start: Float, end: Float, risePx: Float) {
    if (closing) {
        alpha = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
        translationY = 0f
    } else {
        val local = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        alpha = local
        translationY = (1f - local) * risePx
    }
}

/** Overscrolling down past the top builds a pull; releasing beyond [thresholdPx] closes Settings. */
@Composable
private fun rememberPullToClose(
    scrollState: ScrollState,
    pull: MutableFloatState,
    thresholdPx: Float,
    enabled: () -> Boolean,
    onClose: () -> Unit,
): NestedScrollConnection {
    val scope = rememberCoroutineScope()
    val enabledState by rememberUpdatedState(enabled)
    val closeState by rememberUpdatedState(onClose)
    return remember(scrollState, pull, thresholdPx, scope) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull.floatValue <= 0f || available.y >= 0f) return Offset.Zero
                val used = maxOf(available.y, -pull.floatValue)
                pull.floatValue += used
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                if (scrollState.value != 0 || !enabledState()) return Offset.Zero
                pull.floatValue += available.y
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val pulled = pull.floatValue
                if (pulled <= 0f) return Velocity.Zero
                if (pulled > thresholdPx && enabledState()) closeState()
                scope.launch { animate(pulled, 0f) { value, _ -> pull.floatValue = value } }
                return available
            }
        }
    }
}

/** Swallows touches for this subtree until [enabled]; keeps the opening long-press from tapping rows. */
private fun Modifier.blockInputUnless(enabled: () -> Boolean): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (!enabled()) event.changes.forEach { it.consume() }
        }
    }
}
