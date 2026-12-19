package arc.renderer

import arc.texture.Texture
import arc.util.Color

/**
 * Unlit surface state shared by multiple renderables.
 */
class Material private constructor(
    val texture: Texture?,
    val tint: Color,
    val transparent: Boolean,
    val doubleSided: Boolean,
    private val ownsTexture: Boolean
) : AutoCloseable {

    internal var closed = false
        private set

    /**
     * Check that the material is still available for drawing.
     *
     * @throws IllegalStateException If this material has already been closed.
     */
    @Throws(IllegalStateException::class)
    fun requireOpen() {
        check(!closed) { "Material is closed" }
    }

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

        /**
         * Configure an unlit material.
         *
         * @param block Material settings.
         *
         * @return A material with the configured texture and drawing options.
         */
        fun unlit(block: UnlitBuilder.() -> Unit): Material = UnlitBuilder().apply(block).run {
            unlit(texture, tint, transparent, doubleSided, ownsTexture)
        }

        /**
         * Create a surface that does not require a lighting pass.
         *
         * @param texture Optional base color texture.
         * @param tint Color applied to the surface.
         * @param transparent Whether to submit the surface in the transparent pass.
         * @param doubleSided Whether both triangle orientations are visible.
         * @param ownsTexture Whether closing the material releases its texture.
         *
         * @return An unlit material.
         */
        fun unlit(
            texture: Texture? = null,
            tint: Color = Color.WHITE,
            transparent: Boolean = false,
            doubleSided: Boolean = true,
            ownsTexture: Boolean = false
        ) = Material(texture, tint, transparent, doubleSided, ownsTexture)
    }
}
