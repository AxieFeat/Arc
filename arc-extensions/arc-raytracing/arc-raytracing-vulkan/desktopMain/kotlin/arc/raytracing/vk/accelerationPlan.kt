package arc.raytracing.vk

/**
 * An in-place native update requires matching geometry limits and already built storage.
 * Vulkan's size query ignores build mode, so choose it only after comparing the required size.
 */
internal fun canRefitAcceleration(
    update: Boolean,
    previousGeometry: Long,
    geometry: Long,
    allocated: Long,
    required: Long
): Boolean = update && previousGeometry == geometry &&
        allocated > 0 && allocated >= required


/** Pack primitive count and maximum vertex into a collision-free, allocation-free key. */
internal fun accelerationGeometryKey(count: Int, maxVertex: Int): Long =
    (count.toLong() shl Int.SIZE_BITS) or maxVertex.toUInt().toLong()
