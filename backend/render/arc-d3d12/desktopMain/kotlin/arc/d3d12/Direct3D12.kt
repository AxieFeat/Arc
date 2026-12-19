package arc.d3d12

import arc.d3d.DxrBridge
import arc.d3d.D3dDriver
import arc.graphics.GraphicsDriver
import java.nio.ByteBuffer

object Direct3D12 : GraphicsDriver by D3dDriver("d3d12", Native)

internal class Direct3D12Provider : GraphicsDriver by Direct3D12

internal object Native : DxrBridge {

    override fun open(hwnd: Long, debug: Boolean): String {
        val validation = java.lang.Boolean.getBoolean("arc.d3d12.gpuValidation")
        return createDevice(hwnd, debug || validation, validation)
    }

    private external fun createDevice(hwnd: Long, debug: Boolean, gpuValidation: Boolean): String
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
    external override fun texture(id: Int, width: Int, height: Int, depth: Boolean, pixels: ByteArray?)
    external override fun draw(command: IntArray, layout: IntArray, constants: FloatArray)
    external override fun kernel(id: Int, code: ByteArray)
    external override fun dispatch(id: Int, groups: IntArray, bindings: IntArray, constants: IntArray)
    external override fun rayFeatures(): Int
    external override fun storageImage(id: Int, width: Int, height: Int)
    external override fun acceleration(id: Int, top: Boolean, update: Boolean, inputs: IntArray): LongArray
    external override fun rayProgram(id: Int, code: ByteArray, stages: Array<String>, recursion: Int)
    external override fun trace(program: Int, scene: Int, output: Int, storage: Int, constants: IntArray)
    external override fun release(id: Int)
}
