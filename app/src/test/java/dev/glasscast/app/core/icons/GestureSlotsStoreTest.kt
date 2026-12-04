package dev.glasscast.app.core.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestureSlotsStoreTest {
    @Test
    fun serializeAndDeserializeMultiAppChainsRoundTrip() {
        val original = listOf(
            GestureSlot(
                index = 0,
                iconId = "chat",
                chains = mapOf(
                    SlotDirection.CENTER to listOf("com.google.android.apps.messaging"),
                    SlotDirection.LEFT to listOf("com.anthropic.claude", "com.openai.chatgpt", "com.google.android.apps.bard"),
                    SlotDirection.RIGHT to listOf("com.facebook.orca", "com.discord"),
                ),
            ),
            GestureSlot(index = 1),
        )
        val json = GestureSlotsStore.serializeSlots(original)
        val parsed = GestureSlotsStore.deserializeSlots(json, minCount = 4)

        assertEquals(4, parsed.size)
        assertEquals("chat", parsed[0].iconId)
        assertEquals("com.google.android.apps.messaging", parsed[0].centerPackage)
        assertEquals(
            listOf("com.anthropic.claude", "com.openai.chatgpt", "com.google.android.apps.bard"),
            parsed[0].appsFor(SlotDirection.LEFT),
        )
        assertEquals(
            listOf("com.facebook.orca", "com.discord"),
            parsed[0].appsFor(SlotDirection.RIGHT),
        )
        assertNull(parsed[1].centerPackage)
    }

    @Test
    fun deserializeLegacySingleStringFormat() {
        val legacyJson = """[{"index":0,"apps":{"center":"com.phone","left":"com.claude"}}]"""
        val parsed = GestureSlotsStore.deserializeSlots(legacyJson, minCount = 2)
        assertEquals(listOf("com.phone"), parsed[0].appsFor(SlotDirection.CENTER))
        assertEquals(listOf("com.claude"), parsed[0].appsFor(SlotDirection.LEFT))
    }

    @Test
    fun serializeAndDeserializeSpecialDirectionsRoundTrip() {
        val original = listOf(
            GestureSlot(
                index = 0,
                iconId = "phone",
                chains = mapOf(SlotDirection.CENTER to listOf("com.google.android.dialer")),
                specials = mapOf(
                    SlotDirection.UP to SpecialDirectionType.FAVORITE_CONTACTS,
                    SlotDirection.RIGHT to SpecialDirectionType.UPCOMING_EVENTS,
                ),
            ),
        )
        val json = GestureSlotsStore.serializeSlots(original)
        val parsed = GestureSlotsStore.deserializeSlots(json, minCount = 2)

        assertEquals(SpecialDirectionType.FAVORITE_CONTACTS, parsed[0].specialFor(SlotDirection.UP))
        assertEquals(SpecialDirectionType.UPCOMING_EVENTS, parsed[0].specialFor(SlotDirection.RIGHT))
        assertNull(parsed[0].specialFor(SlotDirection.LEFT))
    }

    @Test
    fun gridPresetsHaveExpectedSlotCounts() {
        assertEquals(4, GridPreset.ONE_BY_FOUR.slotCount)
        assertEquals(6, GridPreset.TWO_BY_THREE.slotCount)
        assertEquals(8, GridPreset.TWO_BY_FOUR.slotCount)
        assertEquals(10, GridPreset.TWO_BY_FIVE.slotCount)
    }
}
