package arc.vk.graphics

/** Sparse bindings with a reusable undo record for each unit first changed by the current scope. */
internal class VulkanScopedUnits<T : Any> {

    private class Slot<T : Any>(val unit: Int) {

        var value: T? = null
        var recorded = -1
    }

    private class Undo<T : Any> {

        var slot: Slot<T>? = null
        var value: T? = null
        var recorded = -1
    }

    private val slots = HashMap<Int, Slot<T>>()
    private val history = mutableListOf<Undo<T>>()
    var mark = 0
        private set

    operator fun get(unit: Int): T? = slots[unit]?.value

    fun bind(unit: Int, value: T?, scope: Int = -1) {
        val existing = slots[unit]
        if (existing?.value === value) return
        val slot = existing ?: Slot<T>(unit).also { slots[unit] = it }
        if (scope >= 0 && slot.recorded < scope) remember(slot)
        slot.value = value
        discardEmpty(slot)
    }

    private fun remember(slot: Slot<T>) {
        val undo = if (mark < history.size) history[mark] else Undo<T>().also(history::add)
        undo.slot = slot
        undo.value = slot.value
        undo.recorded = slot.recorded
        slot.recorded = mark++
    }

    fun restore(scope: Int) {
        while (mark > scope) {
            val undo = history[--mark]
            val slot = checkNotNull(undo.slot)
            slot.value = undo.value
            slot.recorded = undo.recorded
            discardEmpty(slot)
            // Keep the scratch entry, not the previously bound texture or sampler.
            undo.slot = null
            undo.value = null
        }
    }

    private fun discardEmpty(slot: Slot<T>) {
        if (slot.value == null && slot.recorded < 0) slots.remove(slot.unit)
    }
}
