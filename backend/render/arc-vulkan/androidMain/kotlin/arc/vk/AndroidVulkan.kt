package arc.vk

import android.view.Surface

/** An Android surface is borrowed for the lifetime of a swapchain. */
internal object AndroidVulkan {

    init {
        System.loadLibrary("arc-vulkan")
    }

    @Suppress("LongParameterList")
    external fun open(
        surface: Surface,
        vertex: ByteArray,
        fragment: ByteArray,
        texture: ByteArray,
        width: Int,
        height: Int,
        vertices: FloatArray
    ): Long

    external fun draw(device: Long, draws: IntArray, count: Int): Boolean

    external fun close(device: Long)
}
