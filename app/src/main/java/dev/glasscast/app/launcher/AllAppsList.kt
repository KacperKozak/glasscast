package dev.glasscast.app.launcher

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import kotlinx.coroutines.launch

internal sealed interface AllAppsEntry {
    val key: String

    data class Header(val letter: Char) : AllAppsEntry {
        override val key: String get() = "header:$letter"
    }

    data class App(val app: LaunchableApp) : AllAppsEntry {
        override val key: String get() = "app:${app.packageName}/${app.activityName}"
    }
}

internal fun appInitial(label: String): Char {
    val ch = label.trimStart().firstOrNull()?.uppercaseChar() ?: return '#'
    return if (ch in 'A'..'Z') ch else '#'
}

/** Alphabetical apps with a letter header before each group; `#` (digits, symbols) sorts first. */
internal fun buildAllAppsEntries(apps: List<LaunchableApp>): List<AllAppsEntry> {
    val sorted = apps.sortedWith(compareBy({ appInitial(it.label) != '#' }, { it.label.lowercase() }))
    val entries = mutableListOf<AllAppsEntry>()
    var current: Char? = null
    sorted.forEach { app ->
        val letter = appInitial(app.label)
        if (letter != current) {
            current = letter
            entries += AllAppsEntry.Header(letter)
        }
        entries += AllAppsEntry.App(app)
    }
    return entries
}

/**
 * Full app list for when you forget an app's name. [appRow] renders each app so rows keep
 * Search's launch, long-press options and drag-to-folder behavior.
 */
@Composable
internal fun AllAppsList(
    apps: List<LaunchableApp>,
    listState: LazyListState,
    appRow: @Composable (LaunchableApp) -> Unit,
    onScrubberBounds: (ComposeRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = remember(apps) { buildAllAppsEntries(apps) }
    val letters = remember(entries) {
        entries.mapIndexedNotNull { index, entry -> (entry as? AllAppsEntry.Header)?.let { it.letter to index } }
    }
    val scope = rememberCoroutineScope()
    val visibleLetter by remember(entries) {
        derivedStateOf {
            when (val entry = entries.getOrNull(listState.firstVisibleItemIndex)) {
                is AllAppsEntry.Header -> entry.letter
                is AllAppsEntry.App -> appInitial(entry.app.label)
                null -> null
            }
        }
    }
    var scrubbedLetter by remember { mutableStateOf<Char?>(null) }

    Row(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(vertical = 6.dp),
        ) {
            items(entries.size, key = { entries[it].key }, contentType = { entries[it]::class }) { index ->
                when (val entry = entries[index]) {
                    is AllAppsEntry.Header -> Text(
                        entry.letter.toString(),
                        color = GlassColors.TextSubtle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 2.dp),
                    )
                    is AllAppsEntry.App -> appRow(entry.app)
                }
            }
        }
        if (letters.size > 1) {
            VerticalLetterScrubber(
                letters = letters,
                activeLetter = scrubbedLetter ?: visibleLetter,
                scrubbing = scrubbedLetter != null,
                onScrub = { letter, index ->
                    scrubbedLetter = letter
                    scope.launch { listState.scrollToItem(index) }
                },
                onScrubEnd = { scrubbedLetter = null },
                // Inset from the edge and kept to the lower part of the screen so the thumb reaches it.
                modifier = Modifier
                    .align(Alignment.Bottom)
                    .fillMaxHeight(0.62f)
                    .padding(end = 22.dp, bottom = 8.dp)
                    .onGloballyPositioned { onScrubberBounds(it.boundsInRoot()) },
            )
        }
    }
}

/** Thin A–Z rail on the right edge; drag along it to jump between letter groups. */
@Composable
private fun VerticalLetterScrubber(
    letters: List<Pair<Char, Int>>,
    activeLetter: Char?,
    scrubbing: Boolean,
    onScrub: (Char, Int) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = LocalGlassTint.current.color
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .width(44.dp)
            .semantics { contentDescription = "Jump to letter" }
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var lastIdx = -1
                    fun dispatch(y: Float) {
                        val height = size.height.coerceAtLeast(1)
                        val idx = ((y / height) * letters.size).toInt().coerceIn(0, letters.lastIndex)
                        if (idx != lastIdx) {
                            lastIdx = idx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val (ch, entryIdx) = letters[idx]
                            onScrub(ch, entryIdx)
                        }
                    }
                    dispatch(down.position.y)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            dispatch(change.position.y)
                        }
                    } finally {
                        onScrubEnd()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxHeight().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            letters.forEach { (ch, _) ->
                val selected = ch == activeLetter
                Text(
                    text = ch.toString(),
                    color = when {
                        selected && scrubbing -> tint
                        selected -> tint.copy(alpha = 0.85f)
                        else -> GlassColors.TextSubtle.copy(alpha = 0.72f)
                    },
                    fontSize = if (selected && scrubbing) 13.sp else 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
