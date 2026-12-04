package dev.glasscast.app.launcher.folderedit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.glasscast.app.core.icons.SlotDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompassLayoutTest {
    private val full = mapOf(
        SlotDirection.CENTER to 1,
        SlotDirection.UP to 5,
        SlotDirection.DOWN to 3,
        SlotDirection.LEFT to 2,
        SlotDirection.RIGHT to 0,
    )

    private fun layout(selected: SlotDirection, w: Float = 388f, h: Float = 420f, counts: Map<SlotDirection, Int> = full) =
        compassGeometry(w, h, selected, counts, emptySet())

    @Test
    fun centerSelectionSitsInTheMiddleWithCompactStacks() {
        val geo = layout(SlotDirection.CENTER)
        assertEquals(Offset(194f, 210f), geo.center)
        val up = geo[SlotDirection.UP]
        assertEquals(5, up.appCenters.size)
        // Step 1 nearest the centre, then tightly overlapped outward.
        assertEquals(-CompassMetrics.SideGap, up.appCenters[0].y, 0.01f)
        assertEquals(CompassMetrics.CompactStep, up.appCenters[0].y - up.appCenters[1].y, 0.01f)
        assertTrue(up.iconSize < CompassMetrics.ArmIcon)
        assertTrue(geo[SlotDirection.RIGHT].emptyRing)
        assertNotNull(geo[SlotDirection.CENTER].pill)
    }

    @Test
    fun upArmExpandsUpwardAndCompassPansDown() {
        val geo = layout(SlotDirection.UP, h = 600f)
        val up = geo[SlotDirection.UP]
        assertTrue(up.expanded)
        assertEquals(CompassMetrics.ArmPitch, up.pitch, 0.01f)
        assertTrue(up.appCenters.zipWithNext().all { (a, b) -> b.y < a.y })
        assertNull("full arm has no + slot", up.addCenter)
        assertTrue(geo.center.y > 300f)
        assertFitsVertically(geo, 600f)
    }

    @Test
    fun downArmExpandsDownwardAndCompassPansUp() {
        val geo = layout(SlotDirection.DOWN, h = 600f)
        val down = geo[SlotDirection.DOWN]
        assertTrue(down.appCenters.zipWithNext().all { (a, b) -> b.y > a.y })
        assertNotNull("room left for a + slot", down.addCenter)
        assertTrue(geo.center.y < 300f)
        assertFitsVertically(geo, 600f)
    }

    @Test
    fun horizontalArmsPanAwayFromTheirSide() {
        val left = layout(SlotDirection.LEFT)
        assertTrue(left.center.x > 194f)
        assertTrue(left[SlotDirection.LEFT].appCenters.zipWithNext().all { (a, b) -> b.x < a.x })
        val right = layout(SlotDirection.RIGHT, counts = full + (SlotDirection.RIGHT to 4))
        assertTrue(right.center.x < 194f)
        assertNotNull(right[SlotDirection.RIGHT].addCenter)
    }

    @Test
    fun shortStageCompressesTheArmButKeepsItOnStage() {
        val geo = layout(SlotDirection.UP, h = 380f)
        val up = geo[SlotDirection.UP]
        assertTrue(up.pitch < CompassMetrics.ArmPitch)
        assertTrue(up.pitch >= CompassMetrics.MinArmPitch)
        assertTrue(geo.center.y - up.reach() >= 0f)
    }

    @Test
    fun armReorderFollowsTheOutwardAxis() {
        // UP arm: index 0 nearest the centre, so dragging upward increases the index.
        val origin = Offset(100f, 500f)
        val arm = ArmTarget(
            direction = SlotDirection.UP,
            origin = origin,
            axis = SlotDirection.UP.outward,
            slots = listOf(Offset(100f, 430f), Offset(100f, 370f), Offset(100f, 310f)),
            rect = Rect(70f, 280f, 130f, 460f),
        )
        assertEquals(2, arm.reorderIndex(0, Offset(100f, 300f)))
        assertEquals(0, arm.reorderIndex(2, Offset(100f, 440f)))
        assertEquals(1, arm.gapIndex(Offset(100f, 400f)))
        assertEquals(3, arm.gapIndex(Offset(100f, 290f)))
    }

    private fun assertFitsVertically(geo: CompassGeometry, height: Float) {
        geo.sides.values.forEach { side ->
            (side.appCenters + listOfNotNull(side.addCenter)).forEach {
                val y = geo.center.y + it.y
                assertTrue("${side.direction} at $y", y - side.iconSize / 2f >= 0f && y + side.iconSize / 2f <= height)
            }
        }
    }
}
