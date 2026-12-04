package dev.glasscast.app.core.icons

import android.content.Context
import android.content.SharedPreferences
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

enum class SlotDirection(val key: String, val label: String) {
    CENTER("center", "Tap"),
    LEFT("left", "Left"),
    RIGHT("right", "Right"),
    UP("up", "Up"),
    DOWN("down", "Down"),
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
class GestureSlotsStore internal constructor(private val prefs: SlotsPrefs) {
    constructor(context: Context) : this(SharedPrefsSlotsPrefs(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)))

    /** Minimal key-value seam so the store's chain logic can be unit-tested without Android. */
    internal interface SlotsPrefs {
        fun getString(key: String): String?
        fun putString(key: String, value: String)
        fun getBoolean(key: String): Boolean
        fun putBoolean(key: String, value: Boolean)
    }

    private class SharedPrefsSlotsPrefs(private val prefs: SharedPreferences) : SlotsPrefs {
        override fun getString(key: String): String? = prefs.getString(key, null)
        override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
        override fun getBoolean(key: String): Boolean = prefs.getBoolean(key, false)
        override fun putBoolean(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    }

    private val _gridPreset = MutableStateFlow(GridPreset.fromId(prefs.getString(KEY_GRID)))
    val gridPreset: StateFlow<GridPreset> = _gridPreset.asStateFlow()

    private val _slots = MutableStateFlow(loadSlots())
    val slots: StateFlow<List<GestureSlot>> = _slots.asStateFlow()

    fun setGridPreset(preset: GridPreset) {
        _gridPreset.value = preset
        prefs.putString(KEY_GRID, preset.id)
        ensureSlotCapacity(preset.slotCount)
    }

    fun seedIfEmpty(initialPackages: List<String>, installedApps: List<LaunchableApp>) {
        // One-time cleanup of previously auto-seeded default single-tap apps while keeping
        // any gesture folders (directional chains or custom folder icons) the user configured.
        if (prefs.getBoolean(KEY_CLEARED_AUTO_SEED)) return
        prefs.putBoolean(KEY_CLEARED_AUTO_SEED, true)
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

    /** Reorders a directional chain in place; no-op for CENTER, out-of-range indices or `from == to`. */
    fun reorderApp(slotIndex: Int, direction: SlotDirection, fromIdx: Int, toIdx: Int) {
        if (direction == SlotDirection.CENTER || fromIdx == toIdx) return
        val chain = _slots.value.getOrNull(slotIndex)?.appsFor(direction) ?: return
        if (fromIdx !in chain.indices || toIdx !in chain.indices) return
        updateSlot(slotIndex) { slot ->
            slot.copy(chains = slot.chains + (direction to reordered(slot.appsFor(direction), fromIdx, toIdx)))
        }
    }

    /**
     * Inserts an app into a chain at [atIndex] (coerced into range). CENTER replaces its single app;
     * directional chains drop any existing copy first, cap at maxApps and lose any special module.
     */
    fun insertApp(slotIndex: Int, direction: SlotDirection, packageName: String, atIndex: Int) {
        updateSlot(slotIndex) { slot ->
            slot.copy(
                chains = slot.chains + (direction to inserted(slot.appsFor(direction), direction, packageName, atIndex)),
                specials = slot.specials - direction,
            )
        }
    }

    /**
     * Moves an app from one direction to another. [toIndex] inserts at that position in the target
     * chain; null appends. CENTER targets replace their single app.
     */
    fun moveApp(slotIndex: Int, from: SlotDirection, packageName: String, to: SlotDirection, toIndex: Int? = null) {
        if (from == to) return
        updateSlot(slotIndex) { slot ->
            val nextChains = slot.chains.toMutableMap()
            val updatedFrom = slot.appsFor(from).filterNot { it == packageName }
            if (updatedFrom.isEmpty()) nextChains.remove(from) else nextChains[from] = updatedFrom

            val target = slot.appsFor(to)
            nextChains[to] = inserted(target, to, packageName, toIndex ?: target.size)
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
        prefs.putString(KEY_SLOTS, serializeSlots(slots))
    }

    private fun loadSlots(): List<GestureSlot> {
        val raw = prefs.getString(KEY_SLOTS) ?: return (0 until MAX_SLOTS).map { GestureSlot(it) }
        return deserializeSlots(raw, MAX_SLOTS)
    }

    companion object {
        private const val PREFS_NAME = "glasscast_gesture_slots"
        private const val KEY_GRID = "grid_preset"
        private const val KEY_SLOTS = "slots_json"
        private const val KEY_CLEARED_AUTO_SEED = "cleared_auto_seed_v1"
        const val MAX_SLOTS = 10

        internal fun reordered(chain: List<String>, fromIdx: Int, toIdx: Int): List<String> =
            chain.toMutableList().apply { add(toIdx, removeAt(fromIdx)) }

        internal fun inserted(chain: List<String>, direction: SlotDirection, packageName: String, atIndex: Int): List<String> {
            if (direction == SlotDirection.CENTER) return listOf(packageName)
            val existing = chain.filterNot { it == packageName }.toMutableList()
            existing.add(atIndex.coerceIn(0, existing.size), packageName)
            return existing.take(direction.maxApps)
        }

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
