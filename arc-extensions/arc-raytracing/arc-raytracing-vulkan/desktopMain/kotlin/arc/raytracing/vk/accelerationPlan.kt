package arc.raytracing.vk

/**
 * An in-place native update requires matching geometry limits and already built storage.
 * Vulkan's size query ignores build mode, so choose it only after comparing the required size.
 */
internal fun canRefitAcceleration(
    dynamic: Boolean,
    update: Boolean,
    previousCount: Int,
    count: Int,
    previousMaxVertex: Int,
    maxVertex: Int,
    allocated: Long,
    required: Long
): Boolean = dynamic && update && previousCount == count && previousMaxVertex == maxVertex &&
        allocated > 0 && allocated >= required
