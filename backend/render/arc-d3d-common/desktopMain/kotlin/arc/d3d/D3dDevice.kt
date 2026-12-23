package arc.d3d

import arc.graphics.AbstractGraphicsDevice
import arc.graphics.Attachment
import arc.graphics.BufferDescription
import arc.graphics.ComputeBinding
import arc.graphics.RgbaImage
import arc.graphics.StorageImage
import arc.graphics.TextureSampling
import arc.texture.Texture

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
