package dev.glasscast.app.launcher.home.slots

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import dev.glasscast.app.core.icons.SlotDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChainGeometryTest {
    private val root = IntSize(1000, 2000)
    private val pitch = 100f
    private val safePad = 50f

    @Test
    fun straightChainWhenEverythingFits() {
        val layout = computeChainLayout(Offset(500f, 1000f), SlotDirection.UP, 3, root, pitch, safePad)
        assertFalse(layout.isWrapped)
        assertEquals(listOf(Offset(500f, 900f), Offset(500f, 800f), Offset(500f, 700f)), layout.centers)
    }

    @Test
    fun downChainNearBottomWrapsIntoInwardRow() {
        val layout = computeChainLayout(Offset(800f, 1900f), SlotDirection.DOWN, 3, root, pitch, safePad)
        assertTrue(layout.isWrapped)
        // Anchor is right of center, so the row expands leftwards on a single clamped Y.
        assertEquals(listOf(Offset(800f, 1950f), Offset(700f, 1950f), Offset(600f, 1950f)), layout.centers)
    }

    @Test
    fun rightChainBendsUpAtEdge() {
        val layout = computeChainLayout(Offset(800f, 1000f), SlotDirection.RIGHT, 3, root, pitch, safePad)
        assertTrue(layout.isWrapped)
        assertEquals(listOf(Offset(900f, 1000f), Offset(900f, 900f), Offset(900f, 800f)), layout.centers)
    }

    @Test
    fun emptyAndCenterProduceNoItems() {
        assertTrue(computeChainLayout(Offset.Zero, SlotDirection.LEFT, 0, root, pitch, safePad).centers.isEmpty())
        assertTrue(computeChainLayout(Offset.Zero, SlotDirection.CENTER, 3, root, pitch, safePad).centers.isEmpty())
    }

    @Test
    fun directionAndProjections() {
        assertEquals(SlotDirection.LEFT, Offset(-10f, 3f).slotDirection())
        assertEquals(SlotDirection.DOWN, Offset(2f, 9f).slotDirection())
        assertEquals(40f, Offset(5f, -40f).axisProjection(SlotDirection.UP))
        assertEquals(5f, Offset(-5f, -40f).perpProjection(SlotDirection.UP))
        assertEquals(0f, Offset(5f, 5f).axisProjection(SlotDirection.CENTER))
    }
}
