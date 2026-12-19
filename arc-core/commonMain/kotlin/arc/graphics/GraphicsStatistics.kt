package arc.graphics

/**
 * Counters for device buffers and geometry submitted through the drawer.
 */
class GraphicsStatistics {

    /**
     * Enable accumulation. Disabled by default.
     */
    var enabled = false

    /**
     * Geometry commands submitted since the last reset.
     */
    var draws = 0L
        private set

    /**
     * Total instances across submitted geometry commands.
     */
    var instances = 0L
        private set

    /**
     * Number of nonempty writes through [GraphicsBuffer].
     */
    var uploads = 0L
        private set

    /**
     * Total user bytes written, excluding device copies.
     */
    var uploadBytes = 0L
        private set

    /**
     * New vertex arrays or graphics pipelines built for mesh commands.
     */
    var geometryCacheMisses = 0L
        private set

    /**
     * Start a new measurement interval without changing [enabled].
     */
    fun reset() {
        draws = 0
        instances = 0
        uploads = 0
        uploadBytes = 0
        geometryCacheMisses = 0
    }

    /**
     * Count a successful native cache insertion.
     */
    fun recordGeometryCacheMiss() {
        if (enabled) geometryCacheMisses++
    }

    /**
     * Count a submitted draw with [count] instances.
     *
     * @param count Number of instances submitted by this draw.
     */
    fun recordDraw(count: Int) {
        if (!enabled) return
        draws++
        instances += count
    }

    /**
     * Count one successful upload of [bytes] bytes.
     *
     * @param bytes Size of this upload in bytes.
     */
    fun recordUpload(bytes: Int) {
        if (!enabled) return
        uploads++
        uploadBytes += bytes
    }
}
