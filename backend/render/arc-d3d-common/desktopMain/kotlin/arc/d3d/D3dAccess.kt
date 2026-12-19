package arc.d3d

import arc.annotations.InternalApi
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.GraphicsDevice
import arc.graphics.StorageImage

@InternalApi
interface DxrBridge : D3dBridge {

    fun rayFeatures(): Int
    fun storageImage(id: Int, width: Int, height: Int)
    fun acceleration(id: Int, top: Boolean, update: Boolean, inputs: IntArray): LongArray
    fun rayProgram(id: Int, code: ByteArray, stages: Array<String>, recursion: Int)
    fun trace(program: Int, scene: Int, output: Int, storage: Int, constants: IntArray)
}

/** Driver extension boundary. No COM pointer crosses into Kotlin. */
@InternalApi
class D3dAccess(private val device: GraphicsDevice, version: Int) {

    private val context = (device as D3dDevice).context

    init {
        require(version == 1 && device.capabilities.accelerationStructures)
        context.checkActive()
    }

    val bridge get() = context.bridge as DxrBridge

    fun checkFrame() = context.checkFrame()

    fun allocate() = context.allocate()

    fun release(id: Int) = context.release(id)

    fun geometry(buffer: GraphicsBuffer, offset: Long, size: Long): Int {
        require(buffer.device === device && BufferUsage.ACCELERATION_STRUCTURE_INPUT in buffer.usage)
        buffer.requireInitialized(offset, size)
        return (buffer as D3dBuffer).id
    }

    fun storage(buffer: GraphicsBuffer): Int {
        require(buffer.device === device && BufferUsage.STORAGE in buffer.usage)
        buffer.requireInitialized(0, buffer.size)
        return (buffer as D3dBuffer).id
    }

    fun storage(image: StorageImage): Int {
        require(image is D3dStorage && image.context === context && image.id != 0)
        return image.id
    }
}
