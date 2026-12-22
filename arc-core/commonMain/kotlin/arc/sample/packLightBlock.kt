package arc.sample

import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Vector4F

internal fun packLightBlock(buffer: PlatformBuffer) {
    data class Light(val color: Vector4F, val positionRadius: Vector4F)

    val capacity = 128 // Must match Light lights[128] in the shader.
    val stride = 2 * 4 * Float.SIZE_BYTES
    require(buffer.remaining() >= capacity * stride) { "Not enough space for the Lights block" }

    val zero = Vector4F(0f, 0f, 0f, 0f)
    val lights = listOf(
        Light(Vector4F(1f, 0f, 0f, 1f), Vector4F(1f, 2f, -1f, 4f)),
        Light(Vector4F(0f, 1f, 0f, 1f), Vector4F(-1f, 0f, 3f, 8f))
    )

    fun writeVector(value: Vector4F) {
        buffer.writeFloat(value.x)
        buffer.writeFloat(value.y)
        buffer.writeFloat(value.z)
        buffer.writeFloat(value.w)
    }

    repeat(capacity) { index ->
        val light = lights.getOrNull(index)
        writeVector(light?.color ?: zero)
        writeVector(light?.positionRadius ?: zero)
    }
}
