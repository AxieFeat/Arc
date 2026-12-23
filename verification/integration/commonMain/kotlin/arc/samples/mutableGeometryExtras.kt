package arc.samples

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement

private const val TRIANGLE_BYTES = 48

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.mutableGeometry() {
    val shader = shader(VERTEX, FRAGMENT)
    val format = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.COLOR).build()

    val source = buffer(TRIANGLE_BYTES, MemoryUsage.STATIC, BufferUsage.TRANSFER_SOURCE)
    val storage = geometry(TRIANGLE_BYTES * 2, MemoryUsage.DYNAMIC)
    val stream = geometry(TRIANGLE_BYTES, MemoryUsage.STREAM)
    val result = buffer(TRIANGLE_BYTES * 2, MemoryUsage.READBACK, BufferUsage.TRANSFER_DESTINATION)
    val vertices = own(VertexBufferView(BufferRange(storage, 0, TRIANGLE_BYTES.toLong()), format, vertices = 3))

    val shaderStorage = runCatching { device.createBuffer(BufferDescription(1, setOf(BufferUsage.STORAGE))) }
    shaderStorage.getOrNull()?.cleanup()
    check(shaderStorage.isSuccess == device.capabilities.compute)
    check(runCatching { source.copyTo(storage, Long.MAX_VALUE, 1) }.isFailure)
    check(runCatching { storage.requireInitialized(0, 1) }.isFailure)
    val expected = ByteArray(TRIANGLE_BYTES * 2)
    val frame = render("mutable", submitted = {
        report["readyAfterSubmit"] = result.isReady.toString()
        check(result.read().contentEquals(expected))
    }) {
        shader.bind()
        packed(TRIANGLE_BYTES + 8) { data ->
            data.position(4)
            data.setLimit(4 + TRIANGLE_BYTES)
            for (side in 0..1) {
                for (vertex in 0..2) {
                    val offset = 4 + vertex * 16
                    data[offset] = side - 0.5f + (vertex - 1) * 0.4f
                    data[offset + 4] = if (vertex == 1) 0.7f else -0.7f
                    data[offset + 8] = 0f
                    data[offset + 12] = if (side == 0) 0xff0000ff.toInt() else 0xffff0000.toInt()
                }

                val destination = side.toLong() * TRIANGLE_BYTES
                if (side == 0) {
                    source.write(data)
                    source.copyTo(stream, TRIANGLE_BYTES.toLong())
                    stream.copyTo(storage, TRIANGLE_BYTES.toLong())
                } else {
                    vertices.write(data, 3)
                }
                check(data.position() == 4 && data.remaining() == TRIANGLE_BYTES)
                context.drawer.draw(vertices)
                storage.copyTo(result, TRIANGLE_BYTES.toLong(), destinationOffset = destination)
                data.readByteArray(TRIANGLE_BYTES).copyInto(expected, destination.toInt())
                data.position(4)
            }
        }
        shader.unbind()
        source.close()
        storage.close()
        stream.close()
    }

    report["readyAfterCapture"] = result.isReady.toString()
    check(result.read().contentEquals(expected) && result.isReady)
    check(frame.argb(frame.width / 4, frame.height / 2) == 0xffff0000.toInt())
    check(frame.argb(frame.width * 3 / 4, frame.height / 2) == 0xff0000ff.toInt())
    check(stats.draws == 2L && stats.uploadBytes == 96L)
    report["draws"] = stats.draws.toString()
    report["uploadBytes"] = stats.uploadBytes.toString()
}

private fun GeometrySample.geometry(size: Int, memory: MemoryUsage) =
    buffer(size, memory, BufferUsage.VERTEX, BufferUsage.TRANSFER_SOURCE, BufferUsage.TRANSFER_DESTINATION)

private const val VERTEX = """
    #version 410
    layout(location = 0) in vec3 position;
    layout(location = 1) in vec4 color;
    out vec4 tint;

    void main() {
        gl_Position = vec4(position, 1.0);
        tint = color;
    }
"""

private const val FRAGMENT = """
    #version 410
    in vec4 tint;
    out vec4 fragColor;

    void main() {
        fragColor = tint;
    }
"""
