package dev.glasscast.app.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import dev.chrisbanes.haze.HazeState
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.hairline
import dev.glasscast.app.ui.theme.modalGlass
import dev.glasscast.app.ui.theme.specularRim

@Composable
internal fun LauncherModal(onDismiss: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val dismiss = rememberUpdatedState(onDismiss)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .background(GlassColors.Scrim)
                .pointerInput(Unit) { detectTapGestures(onTap = { dismiss.value() }) },
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            content = content,
        )
    }
}

internal fun Modifier.launcherModalSurface(title: String, shape: Shape, hazeState: HazeState): Modifier =
    clip(shape)
        .modalGlass(hazeState)
        .specularRim(shape)
        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
        .semantics { paneTitle = title }

/** Dark solid sheet with a single hairline rim: the quiet, unfrosted alternative to [launcherModalSurface]. */
internal fun Modifier.launcherSheetSurface(title: String, shape: Shape): Modifier =
    clip(shape)
        .background(GlassColors.GlassBase.copy(alpha = 0.94f))
        .hairline(shape, 0.09f)
        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
        .semantics { paneTitle = title }
