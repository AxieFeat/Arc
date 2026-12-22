package arc.demo

import arc.graphics.GraphicsBuffer
import arc.graphics.StorageImage
import korlibs.math.geom.Vector3F

/**
 * Ray pipelines own their image and one record per launch pixel. Both change together on resize.
 */
class RayOutput(private val demo: Demo, private val stride: Int) : AutoCloseable {

    private var target: StorageImage? = null
    private var buffer: GraphicsBuffer? = null
    private var width = 0
    private var height = 0

    val image get() = checkNotNull(target)
    val storage get() = checkNotNull(buffer)
    val parameters = IntArray(24)

    init {
        // Bound each storage descriptor to the portable 128 MiB range.
        demo.output.pixelBudget = minOf(demo.output.pixelBudget, 128 * 1024 * 1024 / stride)
    }

    fun prepare() {
        val camera = demo.camera
        // Four std430 vec4 slots after the pipeline-specific constants.
        put(8, camera.eye)
        put(12, camera.backward * -1f)
        put(16, camera.right)
        put(20, camera.vertical)
        val output = demo.output
        if (width == output.width && height == output.height && target != null) return

        close()
        width = output.width
        height = output.height
        target = demo.device.createStorageImage(width, height)
        try {
            buffer = demo.rayStorage(width * height * stride)
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    private fun put(index: Int, vector: Vector3F) {
        parameters[index] = vector.x.toBits()
        parameters[index + 1] = vector.y.toBits()
        parameters[index + 2] = vector.z.toBits()
    }

    override fun close() {
        buffer?.cleanup()
        buffer = null
        target?.cleanup()
        target = null
    }
}
