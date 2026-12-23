package arc.lighting

import arc.DriverLifetime
import arc.graphics.Attachment
import arc.graphics.CullMode
import arc.graphics.RenderContext
import arc.graphics.RenderTexture
import arc.graphics.Subresource
import arc.graphics.TextureDescription
import arc.renderer.Fullscreen
import arc.renderer.program
import arc.texture.Texture
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import korlibs.math.geom.degrees
import kotlin.math.round

/**
 * Each point-light face is a separately renderable subresource. A light-space list is independent
 * of camera visibility, so an off-screen object may still cast a visible shadow.
 */
class ShadowMaps(
    private val context: RenderContext,
    val config: ShadowBudget,
    embedded: Boolean = false
) : AutoCloseable {

    private val size = config.resolution
    private val matrices = arrayOfNulls<Matrix4>(config.maps)
    private val revisions = arrayOfNulls<Long>(config.maps)
    private val keys = Array(config.maps, ::view)
    private val matrixNames = Array(config.maps) { "light$it" }
    private val resolve = shadowReceiver(config)
    private var depthInputs: Array<Texture>? = null
    private var closed = false
    private val lifetime = DriverLifetime()
    private val views = lifetime.acquire {
        RenderTexture(context.device, TextureDescription(Attachment(size, size), layers = config.maps, cube = true))
    }
    private val caster = lifetime.acquire { program(CASTER_VERTEX, CASTER_FRAGMENT, embedded) }
    private val opaque = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(-1, -1, -1, -1)) }
    var updates = 0
        private set

    private fun view(index: Int) = if (index < config.cascades + (if (config.spot) 1 else 0)) {
        Subresource(layer = index)
    } else {
        Subresource(layer = config.maps - 1, face = index - (config.maps - 6))
    }

    /**
     * Supply [revision] to reuse maps while casters, masks and visibility are unchanged.
     * Without a revision the contents of dynamic buffers may change on every frame.
     *
     * @param projections Light-space transforms for the shadow maps.
     * @param casters Geometry that can occlude the light.
     * @param revision Optional revision lookup for each shadow map.
     * @param visible Predicate selecting casters visible from each light.
     */
    fun update(
        projections: List<Matrix4>,
        casters: List<ShadowCaster>,
        revision: ((Int) -> Long)? = null,
        visible: (Int, ShadowCaster) -> Boolean = { _, _ -> true }
    ) {
        checkOpen()
        require(projections.size == matrices.size)
        updates = 0
        context.beginScopedPass(MASK_UNIT).use {
            context.setViewport(0, 0, size, size)
            context.enableDepthTest()
            context.depthMask(true)
            context.setCull(CullMode.NONE)
            caster.bind()
            caster.setUniform("mask", 0)
            for (i in matrices.indices) {
                val stamp = revision?.invoke(i)
                if (stamp != null && matrices[i] == projections[i] && revisions[i] == stamp) continue

                matrices[i] = null
                context.bindTarget(views[keys[i]])
                context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                caster.setUniform("light", projections[i])
                for (item in casters) {
                    if (!item.castsShadow || !visible(i, item)) continue
                    context.bindTexture(item.mask ?: opaque)
                    caster.setUniform("model", item.transform)
                    caster.setUniform("cutoff", item.cutoff)
                    context.drawer.draw(item.mesh)
                }
                matrices[i] = projections[i]
                revisions[i] = stamp
                updates++
            }
            caster.unbind()
        }
    }

    /**
     * Borrow the depth texture of one map, allocating only that target on first access.
     *
     * @param index Map in cascade, spot, then point-face order.
     * @return Depth view owned by these shadow maps. Do not close it separately.
     */
    fun depth(index: Int): Texture {
        checkOpen()
        require(index in keys.indices) { "Invalid shadow map $index" }
        return depthInputs?.get(index) ?: checkNotNull(views[keys[index]].depthTexture)
    }

    /**
     * Resolve shadow visibility on a receiver plane, from local [-1,1] coordinates to world space.
     *
     * @param screen Fullscreen renderer used for the shadow resolve.
     * @param plane Transform for the receiving plane.
     * @param bias Constant offset for the shadow comparison.
     * @param normalBias Offset along the surface normal.
     */
    fun project(screen: Fullscreen, plane: Matrix4, bias: Float = 0.001f, normalBias: Float = 0.002f) {
        checkOpen()
        // The targets never resize. Publish only a complete array so a failed lookup can be retried.
        val inputs = depthInputs ?: Array(config.maps, ::depth).also { depthInputs = it }
        screen.drawTextures(resolve, inputs) {
            setUniform("plane", plane)
            setUniform("bias", bias)
            setUniform("normalBias", normalBias)
            for (i in matrices.indices) {
                setUniform(matrixNames[i], checkNotNull(matrices[i]))
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        depthInputs = null
        lifetime.close()
    }

    private fun checkOpen() {
        check(!closed) { "Shadow maps are closed" }
    }

    companion object {

        private val MASK_UNIT = setOf(0)

        fun cascade(lightView: Matrix4, center: Vector3F, radius: Float, resolution: Int): Matrix4 {
            require(radius > 0f && resolution > 0)
            val texel = 2f * radius / resolution
            val view = lightView.translated(center.x, center.y, center.z)
            val x = round(view.v03 / texel) * texel
            val y = round(view.v13 / texel) * texel
            return Matrix4.fromRows(
                1f / radius, 0f, 0f, -x / radius,
                0f, 1f / radius, 0f, -y / radius,
                0f, 0f, 1f / radius, -view.v23 / radius,
                0f, 0f, 0f, 1f
            ) * lightView
        }

        @Suppress("MagicNumber") // A cube map needs six faces with a 90 degree field of view.
        fun cube(position: Vector3F, near: Float, far: Float): List<Matrix4> {
            val perspective = Matrix4.perspective(90.degrees, 1f, near, far)
            val translate = Matrix4.IDENTITY.translated(-position.x, -position.y, -position.z)
            return List(6) { face ->
                val axis = face / 2
                val sign = if (face % 2 == 0) 1f else -1f
                val rotation = FloatArray(9)
                rotation[axis + 6] = -sign
                rotation[if (axis == 0) 2 else 0] = if (axis == 0) -sign else if (axis == 1) 1f else sign
                rotation[if (axis == 1) 5 else 4] = if (axis == 1) sign else -1f
                perspective * Matrix4.fromRows(
                    rotation[0], rotation[1], rotation[2], 0f,
                    rotation[3], rotation[4], rotation[5], 0f,
                    rotation[6], rotation[7], rotation[8], 0f,
                    0f, 0f, 0f, 1f
                ) * translate
            }
        }
    }
}
