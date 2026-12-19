package arc.raytracing.d3d12

internal class Structure(private val owner: DxrDevice, private val top: Boolean) {

    val id = owner.driver.allocate()
    private var bytes = 0L

    fun build(words: IntArray, refit: Boolean) {
        owner.driver.checkFrame()
        val values = owner.driver.bridge.acceleration(id, top, refit, words)
        val stats = owner.stats
        stats.accelerationBytes += values[0] - bytes
        bytes = values[0]
        stats.scratchBytes = values[1]
        when {
            values[2] == 1L -> stats.refits++
            top -> stats.sceneBuilds++
            else -> stats.geometryBuilds++
        }
    }

    fun release(resource: AutoCloseable) {
        owner.stats.accelerationBytes -= bytes
        owner.release(resource, id)
    }
}
