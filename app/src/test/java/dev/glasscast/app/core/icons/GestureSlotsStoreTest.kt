package dev.glasscast.app.core.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    private class MemoryPrefs : GestureSlotsStore.SlotsPrefs {
        private val values = mutableMapOf<String, Any>()
        override fun getString(key: String): String? = values[key] as? String
        override fun putString(key: String, value: String) { values[key] = value }
        override fun getBoolean(key: String): Boolean = values[key] as? Boolean ?: false
        override fun putBoolean(key: String, value: Boolean) { values[key] = value }
    }

    private fun storeWith(vararg chain: Pair<SlotDirection, List<String>>): GestureSlotsStore {
        val prefs = MemoryPrefs()
        prefs.putString(
            "slots_json",
            GestureSlotsStore.serializeSlots(listOf(GestureSlot(index = 0, chains = mapOf(*chain)))),
        )
        return GestureSlotsStore(prefs)
    }

    private fun GestureSlotsStore.chain(direction: SlotDirection) = slots.value[0].appsFor(direction)

    @Test
    fun reorderAppMovesWithinChain() {
        val store = storeWith(SlotDirection.LEFT to listOf("a", "b", "c", "d"))
        store.reorderApp(0, SlotDirection.LEFT, fromIdx = 0, toIdx = 2)
        assertEquals(listOf("b", "c", "a", "d"), store.chain(SlotDirection.LEFT))
        store.reorderApp(0, SlotDirection.LEFT, fromIdx = 3, toIdx = 0)
        assertEquals(listOf("d", "b", "c", "a"), store.chain(SlotDirection.LEFT))
    }

    @Test
    fun reorderAppIgnoresCenterOutOfBoundsAndSameIndex() {
        val store = storeWith(
            SlotDirection.CENTER to listOf("x"),
            SlotDirection.UP to listOf("a", "b"),
        )
        val before = store.slots.value
        store.reorderApp(0, SlotDirection.UP, fromIdx = 1, toIdx = 1)
        store.reorderApp(0, SlotDirection.UP, fromIdx = 0, toIdx = 2)
        store.reorderApp(0, SlotDirection.UP, fromIdx = -1, toIdx = 0)
        store.reorderApp(0, SlotDirection.CENTER, fromIdx = 0, toIdx = 0)
        assertTrue(before === store.slots.value)
    }

    @Test
    fun insertAppPlacesAtIndexDedupesAndCaps() {
        val store = storeWith(SlotDirection.RIGHT to listOf("a", "b", "c"))
        store.insertApp(0, SlotDirection.RIGHT, "n", atIndex = 1)
        assertEquals(listOf("a", "n", "b", "c"), store.chain(SlotDirection.RIGHT))
        // Existing package moves rather than duplicating; index is coerced into range.
        store.insertApp(0, SlotDirection.RIGHT, "a", atIndex = 99)
        assertEquals(listOf("n", "b", "c", "a"), store.chain(SlotDirection.RIGHT))
        store.insertApp(0, SlotDirection.RIGHT, "e", atIndex = 0)
        store.insertApp(0, SlotDirection.RIGHT, "f", atIndex = 0)
        assertEquals(listOf("f", "e", "n", "b", "c"), store.chain(SlotDirection.RIGHT))
    }

    @Test
    fun insertAppReplacesCenterAndClearsSpecial() {
        val store = storeWith(SlotDirection.CENTER to listOf("x"))
        store.insertApp(0, SlotDirection.CENTER, "y", atIndex = 3)
        assertEquals(listOf("y"), store.chain(SlotDirection.CENTER))

        store.assignSpecial(0, SlotDirection.DOWN, SpecialDirectionType.RECENT_CLIPBOARD)
        store.insertApp(0, SlotDirection.DOWN, "z", atIndex = 0)
        assertEquals(listOf("z"), store.chain(SlotDirection.DOWN))
        assertNull(store.slots.value[0].specialFor(SlotDirection.DOWN))
    }

    @Test
    fun moveAppAppendsOrInsertsAtIndex() {
        val store = storeWith(
            SlotDirection.LEFT to listOf("a", "b"),
            SlotDirection.UP to listOf("u1", "u2"),
        )
        store.moveApp(0, SlotDirection.LEFT, "a", SlotDirection.UP)
        assertEquals(listOf("b"), store.chain(SlotDirection.LEFT))
        assertEquals(listOf("u1", "u2", "a"), store.chain(SlotDirection.UP))

        store.moveApp(0, SlotDirection.LEFT, "b", SlotDirection.UP, toIndex = 1)
        assertTrue(store.chain(SlotDirection.LEFT).isEmpty())
        assertEquals(listOf("u1", "b", "u2", "a"), store.chain(SlotDirection.UP))

        store.moveApp(0, SlotDirection.UP, "u2", SlotDirection.CENTER, toIndex = 0)
        assertEquals(listOf("u2"), store.chain(SlotDirection.CENTER))
        assertEquals(listOf("u1", "b", "a"), store.chain(SlotDirection.UP))
    }
}
