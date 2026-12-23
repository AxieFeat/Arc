package arc.d3d

import arc.buffer.nioView
import arc.graphics.AbstractGraphicsBuffer
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import com.ditchoom.buffer.PlatformBuffer

internal class D3dBuffer(private val context: D3dContext, description: BufferDescription) :
    AbstractGraphicsBuffer(context.device, description) {

    val id = context.allocate()
    private val bridge = context.bridge

    init {
        var flags = 0
        if (BufferUsage.VERTEX in usage) flags = flags or VERTEX
        if (BufferUsage.INDEX in usage) flags = flags or INDEX
        if (memoryUsage == MemoryUsage.READBACK) flags = flags or READBACK
        if (BufferUsage.INDIRECT in usage) flags = flags or INDIRECT
        if (BufferUsage.STORAGE in usage) flags = flags or STORAGE
        bridge.buffer(id, size.toInt(), flags)
    }

    override val isReady: Boolean
        get() {
            checkOpen()
            return !pending || bridge.ready(id)
        }

    private var pending = false

    fun publish(offset: Long, length: Long) = mark(offset, length)

    override fun upload(data: PlatformBuffer, offset: Int, bytes: Int) {
        context.uploads.write(id, offset, data.nioView(), bytes)
    }

    override fun transfer(destination: AbstractGraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) {
        require(destination is D3dBuffer)
        context.checkFrame()
        bridge.copy(id, destination.id, bytes.toInt(), sourceOffset.toInt(), destinationOffset.toInt())
        destination.pending = destination.memoryUsage == MemoryUsage.READBACK
    }

    override fun download(offset: Int, bytes: Int): ByteArray {
        context.checkIdle()
        return bridge.read(id, offset, bytes).also { pending = false }
    }

    override fun downloadInto(offset: Int, destination: ByteArray, destinationOffset: Int, bytes: Int) {
        context.checkIdle()
        bridge.readInto(id, offset, destination, destinationOffset, bytes)
        pending = false
    }

    override fun destroy() = context.release(id)

    private companion object {

        const val VERTEX = 1
        const val INDEX = 2
        const val READBACK = 4
        const val INDIRECT = 8
        const val STORAGE = 16
    }
}
