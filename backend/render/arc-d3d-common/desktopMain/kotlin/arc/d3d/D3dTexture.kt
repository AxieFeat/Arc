package arc.d3d

import arc.graphics.RgbaImage
import arc.texture.Texture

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
