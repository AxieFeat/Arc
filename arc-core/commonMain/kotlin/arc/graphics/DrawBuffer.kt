package arc.graphics

import kotlin.jvm.JvmStatic
import arc.util.checkedProduct
import arc.Arc.single
import arc.annotations.TypeFactory
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexConsumer
import arc.graphics.vertex.VertexFormat
import arc.util.pattern.Cleanable
import arc.annotations.InternalApi
import com.ditchoom.buffer.PlatformBuffer

/**
 * DrawBuffer is an interface that used for setting vertex data.
 * With this buffer you can render any polygon.
 *
 * In simple words - the buffer allows you to specify vertices and their parameters (coordinates, textures, etc.).
 * To specify what parameters the vertices will have, there is [VertexFormat]. As its name suggests,
 * it represents the vertex format for the buffer, i.e., what vertex data will be transferred and in what order.
 * ```kotlin
 * VertexFormat.builder()
 *         .add(VertexFormatElement.POSITION) // <- First element should be position ALWAYS!
 *         .add(VertexFormatElement.COLOR) // <- Any elements, example color.
 *         .build()
 *
 * // Then we can use our format for buffer.
 * ```
 *
 * In addition to the fact that [VertexFormat] allows you to control [DrawBuffer],
 * it is also used to provide parameters to shaders, more details in the [VertexFormat] class
 *
 * @sample arc.sample.drawBufferSample
 */
interface DrawBuffer : VertexConsumer, Cleanable {

    /**
     * Size of buffer.
     *
     * Legacy allocation units: native storage contains bufferSize * 4 bytes, not bufferSize vertices.
     * Use [activeBytes] and the vertex format stride when sizing uploads.
     */
    val bufferSize: Int

    /**
     * Borrowed little-endian vertex storage. The storage and its views expire when this buffer closes.
     */
    val byteBuffer: PlatformBuffer

    /**
     * Count of vertices in this buffer.
     */
    val vertexCount: Int

    /**
     * Initialized bytes occupied by complete vertices; independent from allocation capacity.
     */
    val activeBytes: Int get() = checkedProduct(vertexCount, format.nextOffset)

    /**
     * Represents the drawing mode used for rendering operations within the buffer.
     */
    val mode: DrawerMode

    /**
     * Layout of the packed vertices. The standard writer captures a read-only snapshot at creation,
     * so later edits to the supplied [VertexFormat] cannot reinterpret already packed or uploaded bytes.
     */
    val format: VertexFormat

    /**
     * Validate the last vertex and expose the initialized range for a suballocated upload.
     *
     * @return Buffer exposing the initialized vertex range.
     */
    fun finish(): PlatformBuffer = byteBuffer

    /**
     * Clear current vertex info in the buffer.
     */
    fun clear()

    /**
     * Finishes the last vertex and uploads the active range to an owned vertex buffer.
     * The backend consumes or copies the bytes before returning. More vertices may be appended.
     *
     * @return Vertex buffer containing the completed vertices.
     */
    fun build(): VertexBuffer

    /**
     * Uploads to an owned vertex array buffer with the same source lifetime as [build].
     *
     * @return Vertex array containing the completed vertices.
     */
    fun buildArray(): VertexArrayBuffer

    @InternalApi
    @TypeFactory
    interface Factory {

        fun create(mode: DrawerMode, format: VertexFormat, bufferSize: Int): DrawBuffer
    }

    companion object {

        /**
         * Create new instance of [DrawBuffer].
         *
         * @param mode Draw mode.
         * @param format Vertex setting.
         * @param bufferSize Size for buffer.
         *
         * @return New instance of [DrawBuffer]
         */
        @JvmStatic
        fun of(mode: DrawerMode, format: VertexFormat, bufferSize: Int = 256): DrawBuffer {
            return single<Factory>().create(mode, format, bufferSize)
        }
    }
}
