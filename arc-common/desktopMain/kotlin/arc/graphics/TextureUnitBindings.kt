package arc.graphics

import arc.annotations.InternalApi

/** Captured names for each texture target and sampler on each selected immediate-backend unit. */
@InternalApi
class TextureUnitBindings @PublishedApi internal constructor(
    @PublishedApi internal val units: IntArray,
    @PublishedApi internal val names: IntArray,
    @PublishedApi internal val targets: Int,
) {

    /** Restores all captured objects and leaves the original unit active, even if the pass changed it. */
    inline fun restore(select: (Int) -> Unit, bindTexture: (Int, Int) -> Unit, bindSampler: (Int, Int) -> Unit) {
        preservingUnit(units.last(), select) {
            var offset = 0
            for (unit in units) {
                select(unit)
                for (target in 0 until targets) {
                    bindTexture(target, names[offset++])
                }
                bindSampler(unit, names[offset++])
            }
        }
    }

    /** A validated set of texture units whose final entry is the original active unit. */
    @JvmInline
    value class Selection @PublishedApi internal constructor(@PublishedApi internal val units: IntArray) {

        /** Captures the selected units. Names are stored in the backend's [targets] query order. */
        inline fun capture(targets: Int, select: (Int) -> Unit, texture: (Int) -> Int, sampler: () -> Int): TextureUnitBindings {
            require(targets in 0 until Int.MAX_VALUE && units.size <= Int.MAX_VALUE / (targets + 1)) { "Too many texture bindings" }
            val names = IntArray(units.size * (targets + 1))
            preservingUnit(units.last(), select) {
                var offset = 0
                for (unit in units) {
                    // When only the active unit was requested it is already current throughout capture.
                    if (units.size > 1) select(unit)
                    for (target in 0 until targets) {
                        names[offset++] = texture(target)
                    }
                    names[offset++] = sampler()
                }
            }
            return TextureUnitBindings(units, names, targets)
        }
    }

    companion object {

        /**
         * Selects [requested] units plus [active], or all [available] units if null. No native state
         * changes during validation. Putting the active unit last restores it without an extra native call.
         */
        fun select(requested: Set<Int>?, active: Int, available: Int): Selection {
            require(active in 0 until available) { "Active texture unit $active is outside 0 until $available" }
            if (requested == null) {
                return Selection(IntArray(available) { slot ->
                    when {
                        slot == available - 1 -> active
                        slot < active -> slot
                        else -> slot + 1
                    }
                })
            }
            require(requested.size <= available) { "Too many requested texture units: ${requested.size}" }
            val units = IntArray(requested.size + if (active in requested) 0 else 1)
            var slot = 0
            for (unit in requested) {
                require(unit in 0 until available) { "Texture unit $unit is outside 0 until $available" }
                if (unit != active) units[slot++] = unit
            }
            units[slot] = active
            return Selection(units)
        }

        @PublishedApi
        internal inline fun preservingUnit(active: Int, select: (Int) -> Unit, block: () -> Unit) {
            try {
                block()
            } catch (failure: Throwable) {
                try {
                    select(active)
                } catch (cleanupFailure: Throwable) {
                    failure.addSuppressed(cleanupFailure)
                }
                throw failure
            }
        }
    }
}
