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
import kotlin.math.cos
import kotlin.math.sin

private const val STRIDE = 3 * Float.SIZE_BYTES

fun Demo.rayQuad(): Mesh {
    return rayMesh(floatArrayOf(
        -1f, 0f, -1f, -1f, 0f, 1f, 1f, 0f, 1f,
        1f, 0f, 1f, 1f, 0f, -1f, -1f, 0f, -1f
    ))
}

fun Demo.raySphere(): Mesh {
    val steps = 48
    val rings = steps / 2
    val order = intArrayOf(0, 1, 2, 2, 3, 0)
    val triangles = FloatArray(steps * (rings - 1) * 18)
    var index = 0
    repeat(steps) { i ->
        repeat(rings) { j ->
            for ((vertex, k) in order.withIndex()) {
                if (j == 0 && vertex < 3 || j == rings - 1 && vertex >= 3) continue
                val u = (i + if (k == 1 || k == 2) 1 else 0) * TAU / steps
                val v = ((j + if (k >= 2) 1 else 0).toFloat() / rings - 0.5f) * TAU * 0.5f
                triangles[index++] = cos(u) * cos(v)
                triangles[index++] = sin(v)
                triangles[index++] = -sin(u) * cos(v)
            }
        }
    }

    return rayMesh(triangles)
}

private fun Demo.rayMesh(xyz: FloatArray): Mesh {
    val vertices = xyz.size / 3
    val usage = setOf(BufferUsage.VERTEX, BufferUsage.ACCELERATION_STRUCTURE_INPUT)
    val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    val storage = own(device.createBuffer(BufferDescription(vertices * STRIDE.toLong(), usage)))
    storage.initialize { data ->
        for (component in xyz) {
            data.writeFloat(component)
        }
    }
    val stream = own(VertexBufferView(BufferRange(storage), format, vertices = vertices))

    return Mesh(listOf(stream), rayTracingInput = true)
}

internal fun Demo.rayStorage(bytes: Int): GraphicsBuffer {
    val usage = setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)
    val storage = device.createBuffer(BufferDescription(bytes.toLong(), usage, MemoryUsage.DYNAMIC))
    try {
        storage.initialize { data ->
            val zeros = ByteArray(minOf(bytes, 64 * 1024))
            while (data.remaining() >= zeros.size) {
                data.writeBytes(zeros)
            }
            while (data.remaining() > 0) {
                data.writeInt(0)
            }
        }
    } catch (failure: Throwable) {
        storage.cleanup()
        throw failure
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
