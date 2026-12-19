package arc.d3d

import arc.buffer.nioView
import arc.graphics.AbstractGraphicsBuffer
import arc.graphics.AbstractGraphicsDevice
import arc.graphics.Attachment
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.MemoryUsage
import arc.graphics.RenderTarget
import arc.graphics.RgbaImage
import arc.graphics.StorageImage
import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.texture.Texture
import com.ditchoom.buffer.PlatformBuffer
import java.nio.ByteBuffer

internal class D3dDevice(val context: D3dContext) : AbstractGraphicsDevice(context) {

    override fun checkCurrent() = context.checkActive()

    override fun createComputePipeline(source: String, bindings: List<ComputeBinding>, words: Int) =
        D3dCompute(context, source, bindings.toList(), words)

    override fun createStorageImage(width: Int, height: Int): StorageImage {
        checkCurrent()
        require(capabilities.storageImages)
        return D3dStorage(context, width, height)
    }

    override fun allocate(description: BufferDescription) = D3dBuffer(context, description)

    override fun allocateTexture(width: Int, height: Int, rgba: ByteArray): Texture {
        require(rgba.size == RgbaImage.byteCount(width, height))
        return D3dTexture(context, width, height, rgba, false)
    }

    override fun allocateSampler(sampling: TextureSampling) = D3dSampler(context, sampling)

    override fun allocateTarget(description: Attachment) = D3dTarget(context, description)
}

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
        val source = data.nioView()
        val slice = source.slice(source.position(), bytes)
        val upload = if (slice.isDirect) slice else ByteBuffer.allocateDirect(bytes).put(slice).flip()
        bridge.write(id, offset, upload)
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

    override fun destroy() = context.release(id)

    private companion object {
        const val VERTEX = 1
        const val INDEX = 2
        const val READBACK = 4
        const val INDIRECT = 8
        const val STORAGE = 16
    }
}

internal class D3dSampler(val context: D3dContext, val sampling: TextureSampling) : TextureSampler {

    override val resourceGeneration = context.resourceGeneration
    var closed = false
        private set

    override fun cleanup() {
        closed = true
    }
}

internal class D3dStorage(context: D3dContext, width: Int, height: Int) :
    D3dTexture(context, width, height, null, false), StorageImage

internal open class D3dTexture(
    val context: D3dContext,
    val width: Int,
    val height: Int,
    pixels: ByteArray?,
    depth: Boolean
) : Texture {

    override val resourceGeneration = context.resourceGeneration
    private val owned = pixels != null || this is D3dStorage
    var id = context.allocate()
        private set

    init {
        RgbaImage.byteCount(width, height)
        if (this is D3dStorage) (context.bridge as DxrBridge).storageImage(id, width, height)
        else context.bridge.texture(id, width, height, depth, pixels)
    }

    override fun bind() = context.bindTexture(this)

    override fun unbind() = context.bindTexture(null, 0)

    override fun cleanup() {
        check(owned) { "A borrowed color attachment belongs to the target" }
        dispose()
    }

    fun dispose() {
        if (id == 0) return
        context.release(id)
        id = 0
    }
}

internal class D3dTarget(val context: D3dContext, description: Attachment) : RenderTarget {

    override val resourceGeneration = context.resourceGeneration
    override val depthStencil = description.depthStencil
    override val width get() = colorTexture.width
    override val height get() = colorTexture.height

    override var colorTexture = D3dTexture(context, description.width, description.height, null, depthStencil)
        private set

    override fun resize(width: Int, height: Int): Boolean {
        context.checkFree(this)
        check(colorTexture.id != 0)
        if (this.width == width && this.height == height) return false

        val replacement = D3dTexture(context, width, height, null, depthStencil)
        colorTexture.dispose()
        colorTexture = replacement
        return true
    }

    override fun cleanup() {
        if (colorTexture.id == 0) return
        context.checkFree(this)
        colorTexture.dispose()
    }
}
