package arc.graphics.vertex

import arc.Application
import arc.Arc.single
import arc.annotations.InternalApi
import arc.annotations.TypeFactory
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsDevice
import arc.graphics.MemoryUsage
import arc.util.Color
import arc.util.checkedProduct
import arc.util.pattern.Cleanable
import korlibs.math.geom.Matrix4

/**
 * Standard instance records in column-major order.
 */
object InstanceFormat {

    /**
     * Four floating-point columns.
     */
    val TRANSFORM get() = transform(false)

    /**
     * A transform followed by normalized RGBA8.
     */
    val TRANSFORM_COLOR get() = transform(true)

    private fun transform(color: Boolean): VertexFormat {
        val builder = VertexFormat.builder()
        repeat(4) { builder.add(VertexFormatElement.of("Column$it", it, VertexType.FLOAT, VertexUsage.GENERIC, 4)) }
        if (color) builder.add(VertexFormatElement.COLOR)
        return builder.build()
    }
}

/**
 * Reuse CPU scratch space. An update publishes exactly one upload after the entire block succeeds.
 */
interface InstanceBuffer : Cleanable {

    /** Writable instance storage. */
    val range: BufferRange

    /** Format shared by all records. */
    val format: VertexFormat

    /** Maximum number of records. */
    val capacity: Int

    /** Number of published records. */
    val count: Int

    /** Published byte count. */
    val activeBytes: Int

    /** Replace the entire active list. */
    fun update(block: InstanceWriter.() -> Unit)

    /** Replace exactly [count] records without changing the active list size. */
    fun update(first: Int, count: Int, block: InstanceWriter.() -> Unit)

    /** Verify a draw interval against the currently published records. */
    fun checkRange(first: Int, count: Int)

    /** Use the initialized prefix written by a transfer or a compute kernel. */
    fun publish(count: Int) {
        throw UnsupportedOperationException("External instance updates are unavailable")
    }

    @InternalApi
    @TypeFactory
    interface Factory {

        fun create(range: BufferRange, format: VertexFormat, capacity: Int, owned: Boolean): InstanceBuffer
    }

    companion object {

        /**
         * Allocate an owned vertex buffer and reusable upload scratch space.
         */
        fun create(
            format: VertexFormat,
            capacity: Int,
            memoryUsage: MemoryUsage = MemoryUsage.DYNAMIC,
            device: GraphicsDevice = Application.find().renderContext.device
        ): InstanceBuffer {
            require(capacity > 0 && format.nextOffset > 0)
            val bytes = checkedProduct(capacity, format.nextOffset)
            val buffer = device.createBuffer(BufferDescription(bytes.toLong(), setOf(BufferUsage.VERTEX), memoryUsage))
            try {
                return single<Factory>().create(BufferRange(buffer), format, capacity, true)
            } catch (failure: Throwable) {
                buffer.cleanup()
                throw failure
            }
        }

        /**
         * Borrow a writable vertex slice with a fixed capacity.
         */
        fun view(range: BufferRange, format: VertexFormat, capacity: Int): InstanceBuffer {
            require(BufferUsage.VERTEX in range.buffer.usage && capacity > 0 && format.nextOffset > 0)
            require(capacity.toLong() * format.nextOffset <= range.size)
            return single<Factory>().create(range, format, capacity, false)
        }
    }
}

/**
 * Matrices occupy four consecutive columns. Custom records are supplied as one packed stride.
 */
interface InstanceWriter {

    /** Append a transform with optional normalized color. */
    fun add(matrix: Matrix4, color: Color? = null)

    /** Append one custom record in the selected vertex format. */
    fun add(record: ByteArray)
}
