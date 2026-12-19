package arc.demo

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import com.ditchoom.buffer.PlatformBuffer

private const val STRIDE = 3 * Float.SIZE_BYTES

fun Demo.rayQuad(): Mesh {
    val xy = floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f, 1f, 1f, -1f, 1f, -1f, -1f)
    val vertices = xy.size / 2
    val usage = setOf(BufferUsage.VERTEX, BufferUsage.ACCELERATION_STRUCTURE_INPUT)
    val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    val storage = own(device.createBuffer(BufferDescription(vertices * STRIDE.toLong(), usage)))
    storage.initialize { data ->
        repeat(vertices) { i ->
            data.writeFloat(xy[i * 2])
            data.writeFloat(xy[i * 2 + 1])
            data.writeFloat(0f)
        }
    }
    val stream = own(VertexBufferView(BufferRange(storage), format, vertices = vertices))

    return Mesh(listOf(stream), rayTracingInput = true)
}

fun Demo.rayStorage(bytes: Int): GraphicsBuffer {
    val usage = setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)
    val storage = own(device.createBuffer(BufferDescription(bytes.toLong(), usage, MemoryUsage.DYNAMIC)))
    storage.initialize { data ->
        while (data.remaining() > 0) {
            data.writeInt(0)
        }
    }

    return storage
}

private fun GraphicsBuffer.initialize(write: (PlatformBuffer) -> Unit) {
    val data = BufferFactory.Default.allocate(size.toInt(), ByteOrder.LITTLE_ENDIAN)
    try {
        write(data)
        data.position(0)
        this.write(data)
    } finally {
        data.freeNativeMemory()
    }
}
