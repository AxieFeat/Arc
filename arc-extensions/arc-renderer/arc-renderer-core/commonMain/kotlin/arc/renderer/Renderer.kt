package arc.renderer

import arc.graphics.Camera
import arc.graphics.RenderTarget
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshProvider
import arc.texture.Texture
import arc.util.Color
import korlibs.math.geom.Matrix4

class Material private constructor(
    val texture: Texture?,
    val tint: Color,
    val transparent: Boolean,
    val doubleSided: Boolean,
    private val ownsTexture: Boolean
) : AutoCloseable {

    internal var closed = false
        private set

    fun requireOpen() = check(!closed) { "Material is closed" }

    override fun close() {
        if (closed) return
        if (ownsTexture) texture?.cleanup()
        closed = true
    }

    class UnlitBuilder {

        var texture: Texture? = null
        var tint = Color.WHITE
        var transparent = false
        var doubleSided = true
        var ownsTexture = false
    }

    companion object {

        fun unlit(block: UnlitBuilder.() -> Unit): Material = UnlitBuilder().apply(block).run {
            unlit(texture, tint, transparent, doubleSided, ownsTexture)
        }

        fun unlit(
            texture: Texture? = null,
            tint: Color = Color.WHITE,
            transparent: Boolean = false,
            doubleSided: Boolean = true,
            ownsTexture: Boolean = false
        ) = Material(texture, tint, transparent, doubleSided, ownsTexture)
    }
}

data class Renderable(val mesh: Mesh, val material: Material, val transform: Matrix4 = Matrix4.IDENTITY)

class RenderStats {

    var submitted = 0
    var culled = 0
    var draws = 0
    var instances = 0
    var allocatedSlots = 0
    var growths = 0
}

interface Renderer : AutoCloseable {

    val statistics: RenderStats

    fun begin(viewProjection: Matrix4, target: RenderTarget? = null)

    fun begin(camera: Camera, target: RenderTarget? = null) = begin(camera.combined, target)

    fun draw(mesh: Mesh, material: Material, transform: Matrix4 = Matrix4.IDENTITY, tint: Color = material.tint)

    fun draw(renderable: Renderable) = draw(renderable.mesh, renderable.material, renderable.transform)

    fun draw(model: MeshProvider, material: Material, transform: Matrix4 = Matrix4.IDENTITY) {
        model.meshes.forEach { draw(it, material, transform) }
    }

    fun end()

    fun cancel()

    fun render(camera: Camera, target: RenderTarget? = null, block: Renderer.() -> Unit) =
        render(camera.combined, target, block)

    fun render(viewProjection: Matrix4 = Matrix4.IDENTITY, target: RenderTarget? = null, block: Renderer.() -> Unit) {
        begin(viewProjection, target)
        try {
            block()
            end()
        } finally {
            cancel()
        }
    }
}
