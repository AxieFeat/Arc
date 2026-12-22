package arc.graphics.vertex

import kotlin.jvm.JvmStatic
import arc.Arc.factory
import arc.annotations.InternalApi

/**
 * Represents a format structure for defining vertex attributes and their properties.
 * With VertexFormat you designate what parameters the shader accepts.
 *
 * VertexFormat allows you to control the DrawBuffer and what parameters will be provided to the shader.
 *
 * In example, we have these VertexFormat:
 * ```kotlin
 * val format = VertexFormat.builder()
 *         .add(VertexFormatElement.POSITION) // <- First element should be position ALWAYS!
 *         .add(VertexFormatElement.COLOR) // <- Any elements, example color.
 *         .build()
 * ```
 * With this format we can create a buffer, and also it says what data should be provided to the shader.
 * How it works with [arc.graphics.DrawBuffer] you can see in its class.
 *
 * For providing vertex data to shaders, you should use layouts. The example for VertexFormat above:
 * ```glsl
 * layout (location = 0) in vec3 Position; // <- location = 0 - always is Position.
 * layout (location = 1) in vec4 Color; // <- location = 1 - Our color argument.
 * ```
 * In this example we use position (vec3) and color (vec4) - what about other types?
 * ```plain
 * (That's not all types)
 *
 * VertexFormatElement.POSITION -> vec3
 * VertexFormatElement.COLOR -> vec4
 * VertexFormatElement.UV -> vec2
 * ```
 * To find out what data type a [VertexFormatElement] will have, look at its [VertexType] and [VertexFormatElement.count].
 * In example [VertexFormatElement.POSITION] have [VertexType.FLOAT] -
 * this means that the data type in the shader will be `float`.
 * And it [VertexFormatElement.count] equals 3 - this means that the data type in the shader will have 3 such values
 * (it turns out 3 `float` values in this case).
 * In result, we have `vec3` in glsl shader - vector with 3 `float` values.
 */
interface VertexFormat {

    /**
     * Elements of this format.
     */
    val elements: List<VertexFormatElement>

    /**
     * Offsets list.
     */
    val offsets: List<Int>

    /**
     * Offset of the next element.
     */
    val nextOffset: Int

    /**
     * Normalized element offset.
     */
    val normalElementOffset: Int

    /**
     * Count of elements in this format.
     */
    val count: Int
        get() = elements.size

    /**
     * Add [vertexFormatElement] element for this format.
     *
     * @param vertexFormatElement Some vertex format element.
     */
    fun add(vertexFormatElement: VertexFormatElement)

    /**
     * Is [VertexFormat] contains some [VertexFormatElement].
     *
     * @param vertexFormatElement Some vertex format element.
     *
     * @return Is [VertexFormat] contains vertex element.
     */
    fun contains(vertexFormatElement: VertexFormatElement): Boolean

    /**
     * Get an element from [elements] by [index].
     *
     * @param index Index of element.
     *
     * @return Instance of [VertexFormatElement] .
     */
    fun getElement(index: Int): VertexFormatElement

    /**
     * Get offset for some type.
     *
     * @param usage Type of usage.
     *
     * @return Value of offset for this [usage].
     */
    fun getElementOffset(usage: VertexUsage): Int

    /**
     * Get offset by index.
     *
     * @param index Index in a list.
     *
     * @return Value from a list by index.
     */
    fun getOffset(index: Int): Int

    /**
     * Clear the current instance.
     */
    fun clear()

    /**
     * Optional immutable layout snapshots, independent of delegating [VertexFormat] wrappers.
     * Implement only when every element, offset and stride in the returned snapshot is stable.
     * The same reference may be reused until the source format changes; return a different
     * reference after a structural edit, or null when external mutation cannot be observed.
     * Format mutation must not race with readers.
     */
    interface SnapshotSource {

        /**
         * Snapshot suitable for identity-based layout reuse, or null to resolve the current format every time.
         */
        val layoutSnapshot: VertexFormat?
    }

    /**
     * Use this interface to build own [VertexFormat].
     */
    @InternalApi
    interface Builder : arc.util.pattern.Builder<VertexFormat> {

        /**
         * Add vertex parameter.
         *
         * @param vertexFormat Vertex format.
         *
         * @return Current instance of [Builder].
         */
        fun add(vertexFormat: VertexFormatElement): Builder

        /**
         * Build [VertexFormat].
         *
         * @return New instance of [VertexFormat] with settings from builder.
         */
        override fun build(): VertexFormat
    }

    companion object {

        /**
         * Create new instance of [Builder].
         *
         * @return Builder for a vertex format.
         */
        @JvmStatic
        fun builder(): Builder {
            return factory<Builder>()
        }
    }
}
