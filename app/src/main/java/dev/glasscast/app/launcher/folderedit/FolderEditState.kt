package dev.glasscast.app.launcher.folderedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import dev.glasscast.app.core.icons.SlotDirection

internal enum class TrayMode { Apps, Modules }

/** A just-removed strip app that the "Undo" action can put back at [index]. */
internal data class UndoEntry(
    val slotIndex: Int,
    val direction: SlotDirection,
    val packageName: String,
    val index: Int,
)

/**
 * Session state of the inline folder editor. Remembered once per editor session (not per folder),
 * so tapping another folder in the live grid keeps the selected direction and tray.
 */
@Stable
internal class FolderEditState {
    var selectedDirection by mutableStateOf(SlotDirection.CENTER)
    var trayMode by mutableStateOf(TrayMode.Apps)
    var query by mutableStateOf("")
    var iconPickerOpen by mutableStateOf(false)
    var confirmingClear by mutableStateOf(false)
    var undoEntry by mutableStateOf<UndoEntry?>(null)

    /** Bumped to replay the strip's reject shake. */
    var rejectShakeKey by mutableIntStateOf(0)
        private set

    val searchFocus = FocusRequester()

    /** Modules can't take over the tap (CENTER) direction, so the tray falls back to Apps there. */
    val effectiveTrayMode: TrayMode
        get() = if (selectedDirection == SlotDirection.CENTER) TrayMode.Apps else trayMode

    fun rejectShake() {
        rejectShakeKey++
    }
}

@Composable
internal fun rememberFolderEditState(): FolderEditState = remember { FolderEditState() }
