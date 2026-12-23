package arc.d3d11

import arc.d3d.D3dBridge
import java.nio.ByteBuffer

internal object Native : D3dBridge {

    @Suppress("MagicNumber") // Numeric slots match the Direct3D bridge and shader layout.
    override fun open(hwnd: Long, debug: Boolean): String {
        val limit = when (val value = System.getProperty("arc.d3d11.maxFeatureLevel", "11.1")) {
            "11.1" -> 0xb100
            "11.0" -> 0xb000
            "10.1" -> 0xa100
            "10.0" -> 0xa000
            else -> error("Unsupported Direct3D 11 feature level $value")
        }
        return createDevice(hwnd, debug, limit)
    }

    private external fun createDevice(hwnd: Long, debug: Boolean, limit: Int): String
    external override fun downlevel(): Boolean
    external override fun close()
    external override fun begin(width: Int, height: Int)
    external override fun present(vsync: Boolean)
    external override fun capture(): ByteArray
    external override fun clear(target: Int, flags: Int, red: Float, green: Float, blue: Float, alpha: Float)
    external override fun program(id: Int, vertex: ByteArray, pixel: ByteArray)
    external override fun buffer(id: Int, size: Int, flags: Int)
    external override fun write(id: Int, offset: Int, data: ByteBuffer)
    external override fun copy(source: Int, destination: Int, bytes: Int, from: Int, to: Int)
    external override fun ready(id: Int): Boolean
    external override fun read(id: Int, offset: Int, size: Int): ByteArray
    external override fun readInto(id: Int, offset: Int, destination: ByteArray, destinationOffset: Int, size: Int)
    external override fun texture(id: Int, width: Int, height: Int, depth: Boolean, pixels: ByteArray?)
    external override fun draw(command: IntArray, layout: IntArray, constants: FloatArray)
    external override fun kernel(id: Int, code: ByteArray)
    external override fun dispatch(id: Int, groups: IntArray, bindings: IntArray, constants: IntArray)
    external override fun release(id: Int)
}
