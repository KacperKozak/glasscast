package dev.glasscast.app.core.icons

import android.content.Context
import dev.glasscast.app.core.LaunchableApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class GridPreset(val id: String, val label: String, val rows: Int, val columns: Int) {
    ONE_BY_FOUR("1x4", "1×4", 1, 4),
    TWO_BY_THREE("2x3", "2×3", 2, 3),
    TWO_BY_FOUR("2x4", "2×4", 2, 4),
    TWO_BY_FIVE("2x5", "2×5", 2, 5),
    ;

    val slotCount: Int get() = rows * columns

    companion object {
        fun fromId(id: String?): GridPreset = entries.firstOrNull { it.id == id } ?: TWO_BY_FIVE
    }
}

enum class SlotDirection(val key: String, val symbol: String, val label: String) {
    CENTER("center", "◉", "Tap"),
    LEFT("left", "←", "Left"),
    RIGHT("right", "→", "Right"),
    UP("up", "↑", "Up"),
    DOWN("down", "↓", "Down"),
    ;

    val maxApps: Int get() = if (this == CENTER) 1 else 5

    companion object {
        fun fromKey(key: String): SlotDirection? = entries.firstOrNull { it.key == key }
    }
}

enum class SpecialDirectionType(val key: String, val label: String, val subtitle: String) {
    FAVORITE_CONTACTS("contacts", "Contacts", "Favorite contacts to call"),
    UPCOMING_EVENTS("events", "Events", "Next calendar events"),
    RECENT_CLIPBOARD("clipboard", "Clipboard", "Recent copied items"),
    ;

    companion object {
        fun fromKey(key: String): SpecialDirectionType? = entries.firstOrNull { it.key == key }
    }
}

data class GestureSlot(
    val index: Int,
    val iconId: String? = null,
    val chains: Map<SlotDirection, List<String>> = emptyMap(),
    val specials: Map<SlotDirection, SpecialDirectionType> = emptyMap(),
) {
    val isEmpty: Boolean get() = chains.values.all { it.isEmpty() } && specials.isEmpty()
    val centerPackage: String? get() = chains[SlotDirection.CENTER]?.firstOrNull()
    val primaryPackage: String?
        get() = centerPackage
            ?: chains[SlotDirection.LEFT]?.firstOrNull()
            ?: chains[SlotDirection.RIGHT]?.firstOrNull()
            ?: chains[SlotDirection.UP]?.firstOrNull()
            ?: chains[SlotDirection.DOWN]?.firstOrNull()

    fun appsFor(direction: SlotDirection): List<String> = chains[direction].orEmpty()

    fun specialFor(direction: SlotDirection): SpecialDirectionType? = specials[direction]

    fun allPackages(): List<String> = chains.values.flatten().distinct()

    fun hasDirectionalApps(): Boolean =
        SlotDirection.entries.any {
            it != SlotDirection.CENTER && (appsFor(it).isNotEmpty() || specials[it] != null)
        }
}

/**
 * Persists the Home screen's grid preset (1x4, 2x3, 2x4, 2x5) and 5-way GestureSlot chains.
 * CENTER holds 1 primary tap app; LEFT/RIGHT/UP/DOWN each hold an ordered chain of up to 5 apps.
 */
class GestureSlotsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _gridPreset = MutableStateFlow(GridPreset.fromId(prefs.getString(KEY_GRID, null)))
    val gridPreset: StateFlow<GridPreset> = _gridPreset.asStateFlow()

    private val _slots = MutableStateFlow(loadSlots())
    val slots: StateFlow<List<GestureSlot>> = _slots.asStateFlow()

    fun setGridPreset(preset: GridPreset) {
        _gridPreset.value = preset
        prefs.edit().putString(KEY_GRID, preset.id).apply()
        ensureSlotCapacity(preset.slotCount)
    }

    fun seedIfEmpty(initialPackages: List<String>, installedApps: List<LaunchableApp>) {
        // One-time cleanup of previously auto-seeded default single-tap apps while keeping
        // any gesture folders (directional chains or custom folder icons) the user configured.
        if (prefs.getBoolean(KEY_CLEARED_AUTO_SEED, false)) return
        prefs.edit().putBoolean(KEY_CLEARED_AUTO_SEED, true).apply()
        val current = _slots.value
        val cleaned = current.map { slot ->
            if (slot.iconId == null && !slot.hasDirectionalApps() && slot.centerPackage != null) {
                GestureSlot(index = slot.index)
            } else {
                slot
            }
        }
        if (cleaned != current) saveSlots(cleaned)
    }

    /**
     * Adds an app to a direction's chain (replaces for CENTER; appends up to maxApps for directional chains).
     */
    fun assignApp(slotIndex: Int, direction: SlotDirection, packageName: String) {
        updateSlot(slotIndex) { slot ->
            val nextList = if (direction == SlotDirection.CENTER) {
                listOf(packageName)
            } else {
                val existing = slot.appsFor(direction).filterNot { it == packageName }
                (existing + packageName).take(direction.maxApps)
            }
            slot.copy(
                chains = slot.chains + (direction to nextList),
                specials = slot.specials - direction,
            )
        }
    }

    fun assignSpecial(slotIndex: Int, direction: SlotDirection, special: SpecialDirectionType) {
        if (direction == SlotDirection.CENTER) return
        updateSlot(slotIndex) { slot ->
            slot.copy(
                chains = slot.chains - direction,
                specials = slot.specials + (direction to special),
            )
        }
    }

    fun moveApp(slotIndex: Int, from: SlotDirection, packageName: String, to: SlotDirection) {
        if (from == to) return
        updateSlot(slotIndex) { slot ->
            val nextChains = slot.chains.toMutableMap()
            val updatedFrom = slot.appsFor(from).filterNot { it == packageName }
            if (updatedFrom.isEmpty()) nextChains.remove(from) else nextChains[from] = updatedFrom

            val updatedTo = if (to == SlotDirection.CENTER) {
                listOf(packageName)
            } else {
                (slot.appsFor(to).filterNot { it == packageName } + packageName).take(to.maxApps)
            }
            nextChains[to] = updatedTo
            slot.copy(chains = nextChains, specials = slot.specials - to)
        }
    }

    fun removeApp(slotIndex: Int, direction: SlotDirection, packageName: String) {
        updateSlot(slotIndex) { slot ->
            val remaining = slot.appsFor(direction).filterNot { it == packageName }
            val nextChains = if (remaining.isEmpty()) slot.chains - direction else slot.chains + (direction to remaining)
            slot.copy(
                chains = nextChains,
                iconId = if (nextChains.isEmpty() && slot.specials.isEmpty()) null else slot.iconId,
            )
        }
    }

    fun clearDirection(slotIndex: Int, direction: SlotDirection) {
        updateSlot(slotIndex) { slot ->
            val nextChains = slot.chains - direction
            val nextSpecials = slot.specials - direction
            slot.copy(
                chains = nextChains,
                specials = nextSpecials,
                iconId = if (nextChains.isEmpty() && nextSpecials.isEmpty()) null else slot.iconId,
            )
        }
    }

    fun setSlotIcon(slotIndex: Int, iconId: String?) {
        updateSlot(slotIndex) { slot -> slot.copy(iconId = iconId) }
    }

    fun clearSlot(slotIndex: Int) {
        updateSlot(slotIndex) { GestureSlot(index = slotIndex) }
    }

    fun swapSlots(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex || fromIndex < 0 || toIndex < 0) return
        val current = _slots.value.toMutableList()
        val maxIdx = maxOf(fromIndex, toIndex)
        while (current.size <= maxIdx) current.add(GestureSlot(current.size))
        val fromSlot = current[fromIndex]
        val toSlot = current[toIndex]
        current[fromIndex] = toSlot.copy(index = fromIndex)
        current[toIndex] = fromSlot.copy(index = toIndex)
        saveSlots(current)
    }

    private fun ensureSlotCapacity(required: Int) {
        val current = _slots.value
        if (current.size >= required) return
        val extended = current + (current.size until maxOf(required, MAX_SLOTS)).map { GestureSlot(it) }
        saveSlots(extended)
    }

    private fun updateSlot(index: Int, transform: (GestureSlot) -> GestureSlot) {
        val current = _slots.value.toMutableList()
        while (current.size <= index) current.add(GestureSlot(current.size))
        current[index] = transform(current[index])
        saveSlots(current)
    }

    private fun saveSlots(slots: List<GestureSlot>) {
        _slots.value = slots
        prefs.edit().putString(KEY_SLOTS, serializeSlots(slots)).apply()
    }

    private fun loadSlots(): List<GestureSlot> {
        val raw = prefs.getString(KEY_SLOTS, null) ?: return (0 until MAX_SLOTS).map { GestureSlot(it) }
        return deserializeSlots(raw, MAX_SLOTS)
    }

    companion object {
        private const val PREFS_NAME = "glasscast_gesture_slots"
        private const val KEY_GRID = "grid_preset"
        private const val KEY_SLOTS = "slots_json"
        private const val KEY_CLEARED_AUTO_SEED = "cleared_auto_seed_v1"
        const val MAX_SLOTS = 10

        internal fun serializeSlots(slots: List<GestureSlot>): String {
            val arr = JSONArray()
            slots.forEach { slot ->
                val obj = JSONObject()
                obj.put("index", slot.index)
                if (slot.iconId != null) obj.put("iconId", slot.iconId)
                val appsObj = JSONObject()
                slot.chains.forEach { (dir, pkgs) ->
                    if (pkgs.isNotEmpty()) {
                        val listArr = JSONArray()
                        pkgs.forEach { listArr.put(it) }
                        appsObj.put(dir.key, listArr)
                    }
                }
                obj.put("apps", appsObj)
                if (slot.specials.isNotEmpty()) {
                    val specialsObj = JSONObject()
                    slot.specials.forEach { (dir, special) ->
                        specialsObj.put(dir.key, special.key)
                    }
                    obj.put("specials", specialsObj)
                }
                arr.put(obj)
            }
            return arr.toString()
        }

        internal fun deserializeSlots(raw: String, minCount: Int = MAX_SLOTS): List<GestureSlot> {
            val map = mutableMapOf<Int, GestureSlot>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val idx = obj.optInt("index", i)
                    val iconId = obj.optString("iconId").takeIf { it.isNotEmpty() }
                    val appsObj = obj.optJSONObject("apps")
                    val chains = mutableMapOf<SlotDirection, List<String>>()
                    if (appsObj != null) {
                        val keys = appsObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val dir = SlotDirection.fromKey(k) ?: continue
                            val value = appsObj.opt(k)
                            val pkgs = when (value) {
                                is JSONArray -> (0 until value.length())
                                    .mapNotNull { j -> value.optString(j).takeIf { it.isNotEmpty() } }
                                is String -> listOfNotNull(value.takeIf { it.isNotEmpty() })
                                else -> emptyList()
                            }.distinct().take(dir.maxApps)
                            if (pkgs.isNotEmpty()) chains[dir] = pkgs
                        }
                    }
                    val specialsObj = obj.optJSONObject("specials")
                    val specials = mutableMapOf<SlotDirection, SpecialDirectionType>()
                    if (specialsObj != null) {
                        val keys = specialsObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val dir = SlotDirection.fromKey(k)?.takeIf { it != SlotDirection.CENTER } ?: continue
                            val special = SpecialDirectionType.fromKey(specialsObj.optString(k)) ?: continue
                            specials[dir] = special
                            chains.remove(dir)
                        }
                    }
                    map[idx] = GestureSlot(index = idx, iconId = iconId, chains = chains, specials = specials)
                }
            }
            val total = maxOf(minCount, (map.keys.maxOrNull() ?: -1) + 1)
            return (0 until total).map { idx -> map[idx] ?: GestureSlot(idx) }
        }
    }
}
