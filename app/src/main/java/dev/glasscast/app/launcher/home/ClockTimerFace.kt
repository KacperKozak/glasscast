package dev.glasscast.app.launcher.home

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import kotlin.math.abs

/** Minutes offered while pulling the clock down: fine steps first, then coarser ones. */
internal val TimerSteps: List<Int> = buildList {
    addAll(1..5)
    addAll(10..60 step 5)
    addAll(listOf(75, 90, 105, 120, 150, 180, 240))
}

/** Step index (−1 = none) for a downward pull of [pullPx] past the slop, one step per [stepPx]. */
internal fun timerStepIndex(pullPx: Float, stepPx: Float): Int =
    if (pullPx <= 0f) -1 else (pullPx / stepPx).toInt().coerceAtMost(TimerSteps.lastIndex)

internal fun formatTimerMinutes(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/**
 * The big Home clock. Tap opens the clock app; pull down to dial a timer (1–5, then 10, 15… min)
 * and release to start it in the clock app. Pull back up to cancel.
 */
@Composable
internal fun ClockTimerFace(time: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val tint = LocalGlassTint.current.color
    var dialing by remember { mutableStateOf(false) }
    var stepIndex by remember { mutableIntStateOf(-1) }

    Box(
        modifier
            .semantics {
                contentDescription = "Clock. Tap to open, pull down to set a timer"
                onClick { openClockApp(context); true }
            }
            .pointerInput(Unit) {
                val stepPx = 16.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = viewConfiguration.touchSlop
                    var claimed = false
                    var tapped = false
                    var lastIdx = -1
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // The Home long-press (Settings) or another handler took the gesture.
                            if (change.isConsumed) break
                            val delta = change.position - down.position
                            if (!change.pressed) {
                                if (claimed) {
                                    change.consume()
                                    TimerSteps.getOrNull(lastIdx)?.let { startTimer(context, it) }
                                } else if (delta.getDistance() <= slop &&
                                    change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                                ) {
                                    tapped = true
                                }
                                break
                            }
                            if (!claimed) {
                                if (delta.getDistance() <= slop) continue
                                // Only a downward pull is ours; up (Search) and sideways stay with Home.
                                if (delta.y <= 0f || abs(delta.x) > abs(delta.y)) break
                                claimed = true
                                dialing = true
                            }
                            change.consume()
                            val idx = timerStepIndex(delta.y - slop, stepPx)
                            if (idx != lastIdx) {
                                lastIdx = idx
                                stepIndex = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    } finally {
                        dialing = false
                        stepIndex = -1
                    }
                    // A held press is the Home long-press (Settings); it consumes, so we never get here.
                    if (tapped) openClockApp(context)
                }
            },
    ) {
        val minutes = TimerSteps.getOrNull(stepIndex)
        AnimatedContent(
            targetState = dialing,
            transitionSpec = { fadeIn(tween(140, delayMillis = 60)) togetherWith fadeOut(tween(70)) },
            label = "clockTimerFace",
        ) { isDialing ->
            if (!isDialing) {
                Text(
                    text = time,
                    color = GlassColors.TextPrimary,
                    fontSize = 78.sp,
                    lineHeight = 82.sp,
                    letterSpacing = (-2).sp,
                    fontWeight = FontWeight.ExtraLight,
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = minutes?.let { if (it < 60 || it % 60 != 0) "$it" else "${it / 60}" } ?: "–",
                        color = if (minutes != null) tint else GlassColors.TextSubtle,
                        fontSize = 78.sp,
                        lineHeight = 82.sp,
                        letterSpacing = (-2).sp,
                        fontWeight = FontWeight.ExtraLight,
                    )
                    Text(
                        text = when {
                            minutes == null -> "release to cancel"
                            minutes >= 60 && minutes % 60 == 0 -> "h timer"
                            else -> "min timer"
                        },
                        color = GlassColors.TextSubtle,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(start = 10.dp, bottom = 14.dp),
                    )
                }
            }
        }
    }
}

private fun openClockApp(context: Context) {
    val opened = runCatching {
        context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!opened) Toast.makeText(context, "No clock app found", Toast.LENGTH_SHORT).show()
}

/** Starts the timer in the system clock app so it rings and survives the launcher being killed. */
private fun startTimer(context: Context, minutes: Int) {
    val intent = Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val started = runCatching { context.startActivity(intent) }.isSuccess
    Toast.makeText(
        context,
        if (started) "Timer · ${formatTimerMinutes(minutes)}" else "No clock app can set timers",
        Toast.LENGTH_SHORT,
    ).show()
}
