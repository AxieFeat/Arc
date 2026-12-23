package arc.lighting

import arc.graphics.GraphicsDevice
import arc.shader.ShaderInstance
import arc.shader.UniformBuffer
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Vector3F

private const val CHANNEL_MAX = 255f

/**
 * The shader and the host share a std140 array of three vec4s per light.
 * Keep declaration order on overflow so that the retained lights never flicker.
 */
class ForwardLights(
    device: GraphicsDevice,
    private val shader: ShaderInstance,
    budget: Int = device.capabilities.maxUniformBlockSize
) : AutoCloseable {

    private val records = reflectedCount(shader.fragment)
    private val bytes = records * STRIDE
    val capacity = minOf(records, budget.coerceAtLeast(0) / STRIDE)
    private val previous = arrayOfNulls<Light>(capacity)
    private val buffer: UniformBuffer
    var dropped = 0
        private set
    var uploadedBytes = 0
        private set
    var offset = 0
        private set

    init {
        require(bytes <= device.capabilities.maxUniformBlockSize) { "Lights requires $bytes bytes" }
        buffer = UniformBuffer.of(bytes)
    }

    fun upload(scene: Lighting) {
        val lights = scene.lights
        val count = minOf(capacity, lights.size)
        dropped = lights.size - count
        uploadedBytes = 0
        var i = 0
        while (i < count) {
            if (previous[i] == lights[i]) {
                i++
                continue
            }
            val first = i
            while (i < count && previous[i] != lights[i]) {
                i++
            }
            offset = first * STRIDE
            val size = (i - first) * STRIDE
            buffer.update(offset, size) {
                for (j in first until i) {
                    putLight(lights[j])
                }
            }
            for (j in first until i) {
                previous[j] = lights[j]
            }
            uploadedBytes += size
        }
        shader.uploadUniformBuffer("Lights", buffer)
        shader.setUniform("lightCount", count)
    }

    override fun close() = buffer.cleanup()

    companion object {

        const val STRIDE = 48
        private val ARRAY = Regex("""uniform\s+Lights\s*\{\s*Light\s+lights\s*\[\s*(\d+)\s*]\s*;\s*}""")
        private val RECORD = Regex(
            """struct\s+Light\s*\{\s*vec4\s+color\s*;\s*vec4\s+positionRadius\s*;\s*vec4\s+directionCone\s*;\s*}"""
        )

        fun reflectedCount(source: String): Int {
            require(RECORD.containsMatchIn(source)) { "Incompatible Light layout" }
            val count = requireNotNull(ARRAY.find(source)) { "Missing Lights block" }.groupValues[1].toInt()
            require(count in 1..Int.MAX_VALUE / STRIDE)
            return count
        }
    }
}

private val ZERO = Vector3F(0f, 0f, 0f)

internal fun PlatformBuffer.putLight(light: Light) {
    val color = light.color
    writeFloat(color.red / CHANNEL_MAX)
    writeFloat(color.green / CHANNEL_MAX)
    writeFloat(color.blue / CHANNEL_MAX)
    writeFloat(light.intensity * color.alpha.toFloat())
    when (light) {
        is Directional -> {
            put(ZERO, 0f)
            put(light.direction, -1f)
        }
        is Point -> {
            put(light.position, light.radius)
            put(ZERO, -1f)
        }
        is Spot -> {
            put(light.position, light.radius)
            put(light.direction, light.cosine)
        }
    }
}

private fun PlatformBuffer.put(vector: Vector3F, w: Float) {
    writeFloat(vector.x)
    writeFloat(vector.y)
    writeFloat(vector.z)
    writeFloat(w)
}
