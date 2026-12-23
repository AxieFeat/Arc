package arc.shader

import arc.Arc.single
import arc.annotations.TypeFactory
import arc.graphics.ContextResource
import arc.util.pattern.Bindable
import arc.util.pattern.Cleanable
import arc.annotations.InternalApi
import com.ditchoom.buffer.PlatformBuffer
import kotlin.jvm.JvmStatic

/**
 * A buffer holding the byte layout of a shader uniform block. A packed vertex color occupies
 * four bytes, but a `std140` `vec4` of floats occupies sixteen. Do not use vertex format sizes
 * to calculate uniform strides.
 *
 * ```glsl
 * struct Light {
 *     vec4 color;
 *     vec4 positionRadius; // xyz: position, w: radius
 * };
 * layout(std140) uniform Lights {
 *     Light lights[128];
 * };
 * ```
 * Each light occupies 32 bytes. `color` starts at byte 0, `positionRadius` at byte 16,
 * and its radius component at byte 28. The array occupies 4096 bytes. Register the buffer with
 * the resources that own the shader so it stays alive during every draw that uses this binding:
 *
 * ```kotlin
 * val capacity = 128
 * val stride = 2 * 4 * Float.SIZE_BYTES
 * val buffer = resources.own(UniformBuffer.of(capacity * stride))
 * buffer.update { packLightBlock(this) } // The writer is shown below.
 * shader.uploadUniformBuffer("Lights", buffer)
 * ```
 *
 * @sample arc.sample.packLightBlock
 */
interface UniformBuffer : Cleanable, Bindable, ContextResource {

    /**
     * Max size of this uniform buffer in bytes.
     */
    val size: Int

    /**
     * Updates data in buffer with new values.
     *
     * @param data New data for writing to buffer.
     *
     * @throws IllegalArgumentException If size of [data] > [size].
     */
    @Throws(IllegalArgumentException::class)
    fun update(data: PlatformBuffer)

    /**
     * Updates data in buffer with new values.
     *
     * @param size Size of buffer.
     * @param data Configuring of buffer. The implementation prepares the buffer for reading after the callback.
     *
     * @throws IllegalArgumentException If size of [data] > [size].
     */
    @Throws(IllegalArgumentException::class)
    fun update(size: Int = this.size, data: PlatformBuffer.() -> Unit)

    /**
     * Replace a byte range starting at [offset] and preserve all other records.
     *
     * @param offset First byte in the buffer range.
     * @param size Number of bytes to update.
     * @param data Writer that fills the selected uniform range.
     */
    fun update(offset: Int, size: Int, data: PlatformBuffer.() -> Unit) {
        require(offset == 0) { "Partial uniform updates are unavailable" }
        update(size, data)
    }

    @TypeFactory
    @InternalApi
    interface Factory {

        fun create(size: Int): UniformBuffer
    }

    companion object {

        /**
         * Create new instance of [UniformBuffer].
         *
         * @param size Size of buffer.
         *
         * @return New instance of [UniformBuffer].
         */
        @JvmStatic
        fun of(size: Int): UniformBuffer {
            return single<Factory>().create(size)
        }
    }
}
