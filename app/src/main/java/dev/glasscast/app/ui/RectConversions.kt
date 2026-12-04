package dev.glasscast.app.ui

import android.graphics.Rect
import androidx.compose.ui.geometry.Rect as ComposeRect
import kotlin.math.roundToInt

internal fun ComposeRect.toAndroidRect(): Rect =
    Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())
