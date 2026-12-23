package arc.vk

import android.view.Surface
import arc.graphics.RgbaImage

/**
 * Owns a presentation queue and swapchain on the Android render thread.
 */
@Suppress("MagicNumber") // Indices match the native surface command layout.
class VulkanSurface(
    surface: Surface,
    vertex: ByteArray,
    fragment: ByteArray,
    texture: RgbaImage,
    vertices: FloatArray
) : AutoCloseable {

    private var device = AndroidVulkan.open(surface, vertex, fragment, texture.pixels, texture.width, texture.height, vertices)
    private val thread = Thread.currentThread()

    private val vertexCount = vertices.size / 4
    private var commands = IntArray(7 * 8)
    private var size = 0

    /**
     * Records a triangle list with one float4 vertex constant.
     *
     * @param first First vertex to draw.
     * @param count Number of vertices to submit.
     * @param instances Number of instances to submit.
     * @param parameters Values consumed by the current shader invocation.
     */
    fun triangles(first: Int, count: Int, instances: Int, parameters: FloatArray) {
        check(thread === Thread.currentThread() && device != 0L)
        require(first >= 0 && count >= 0 && first <= vertexCount - count && instances >= 0 && parameters.size == 4)
        if (size == commands.size) commands = commands.copyOf(size * 2)
        commands[size++] = first
        commands[size++] = count
        commands[size++] = instances
        for (value in parameters) {
            commands[size++] = value.toRawBits()
        }
    }

    fun present(): Boolean {
        check(thread === Thread.currentThread() && device != 0L)
        val count = size / 7
        size = 0
        return AndroidVulkan.draw(device, commands, count)
    }

    override fun close() {
        if (device == 0L) return
        check(thread === Thread.currentThread())
        AndroidVulkan.close(device)
        device = 0L
    }
}
