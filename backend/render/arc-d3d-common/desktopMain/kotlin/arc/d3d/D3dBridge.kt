package arc.d3d

import arc.annotations.InternalApi
import java.nio.ByteBuffer

/**
 * Each library owns one device per render thread. Only the window handle is borrowed.
 */
@InternalApi
@Suppress("TooManyFunctions", "LongParameterList") // Keep JNI entry points on the class exported by the native library.
interface D3dBridge {

    fun open(hwnd: Long, debug: Boolean): String
    fun downlevel(): Boolean = false
    fun close()
    fun begin(width: Int, height: Int)
    fun present(vsync: Boolean)
    fun capture(): ByteArray
    fun clear(target: Int, flags: Int, red: Float, green: Float, blue: Float, alpha: Float)
    fun program(id: Int, vertex: ByteArray, pixel: ByteArray)
    fun buffer(id: Int, size: Int, flags: Int)
    fun write(id: Int, offset: Int, data: ByteBuffer)
    fun copy(source: Int, destination: Int, bytes: Int, from: Int, to: Int)
    fun ready(id: Int): Boolean
    fun read(id: Int, offset: Int, size: Int): ByteArray
    fun readInto(id: Int, offset: Int, destination: ByteArray, destinationOffset: Int, size: Int) {
        require(offset >= 0 && size >= 0 && destinationOffset >= 0 && destinationOffset <= destination.size - size)
        if (size != 0) read(id, offset, size).copyInto(destination, destinationOffset, endIndex = size)
    }
    fun texture(id: Int, width: Int, height: Int, depth: Boolean, pixels: ByteArray?)
    fun draw(command: IntArray, layout: IntArray, constants: FloatArray)
    fun kernel(id: Int, code: ByteArray)
    fun dispatch(id: Int, groups: IntArray, bindings: IntArray, constants: IntArray)
    fun release(id: Int)
}
