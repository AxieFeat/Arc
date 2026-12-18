package arc.lighting

import arc.graphics.Attachment
import arc.graphics.CullMode
import arc.graphics.RenderContext
import arc.graphics.RenderTexture
import arc.graphics.Subresource
import arc.graphics.TextureDescription
import arc.graphics.vertex.Mesh
import arc.renderer.Fullscreen
import arc.renderer.program
import arc.texture.Texture
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import korlibs.math.geom.degrees
import kotlin.math.round

data class ShadowCaster(
    val mesh: Mesh,
    val transform: Matrix4,
    val mask: Texture? = null,
    val cutoff: Float = 0.5f,
    val castsShadow: Boolean = true
)

data class ShadowBudget(val resolution: Int, val cascades: Int, val point: Boolean, val spot: Boolean) {

    val maps = cascades + (if (point) 6 else 0) + (if (spot) 1 else 0)
    val bytes get() = resolution.toLong() * resolution * maps * 8

    init {
        require(cascades in 1..4 && resolution > 0)
    }

    fun fit(memory: Long, units: Int): ShadowBudget {
        var config = this
        while (config.maps > units || config.bytes > memory) {
            config = when {
                config.maps <= units && config.resolution > 64 -> config.copy(resolution = config.resolution / 2)
                config.point -> config.copy(point = false)
                config.cascades > 1 -> config.copy(cascades = config.cascades - 1)
                config.spot -> config.copy(spot = false)
                else -> error("Insufficient budget for one shadow map")
            }
        }
        return config
    }
}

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
    private val views = RenderTexture(context.device, TextureDescription(Attachment(size, size), layers = config.maps, cube = true))
    private val caster = program(CASTER_VERTEX, CASTER_FRAGMENT, embedded)
    private val opaque = context.createRgbaTexture(1, 1, byteArrayOf(-1, -1, -1, -1))
    private val matrices = arrayOfNulls<Matrix4>(config.maps)
    private val revisions = arrayOfNulls<Long>(config.maps)
    private val resolve = receiver(config)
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
     */
    fun update(
        projections: List<Matrix4>,
        casters: List<ShadowCaster>,
        revision: ((Int) -> Long)? = null,
        visible: (Int, ShadowCaster) -> Boolean = { _, _ -> true }
    ) {
        require(projections.size == matrices.size)
        updates = 0
        context.beginScopedPass(setOf(0)).use {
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
                context.bindTarget(views[view(i)])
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

    fun depth(index: Int) = checkNotNull(views[view(index)].depthTexture)

    /** Resolve shadow visibility on a receiver plane, from local [-1,1] coordinates to world space. */
    fun project(screen: Fullscreen, plane: Matrix4, bias: Float = 0.001f, normalBias: Float = 0.002f) {
        screen.drawTextures(resolve, Array(config.maps, ::depth)) {
            setUniform("plane", plane)
            setUniform("bias", bias)
            setUniform("normalBias", normalBias)
            for (i in matrices.indices) setUniform("light$i", checkNotNull(matrices[i]))
        }
    }

    override fun close() {
        opaque.cleanup()
        caster.cleanup()
        views.close()
    }

    companion object {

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

        @Suppress("MagicNumber")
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

private fun receiver(config: ShadowBudget): String {
    val slots = 0 until config.maps
    val resources = slots.joinToString("\n") { "uniform sampler2D source$it;\nuniform mat4 light$it;" }
    val tests = slots.joinToString("\n") {
        val group = when {
            it < config.cascades -> "sun"
            it == config.cascades && config.spot -> "spot"
            else -> "point"
        }
        "if ($group < 0.0) $group = pcf(source$it, light$it * world);"
    }
    return """
        #version 410
        $resources
        uniform mat4 plane;
        uniform float bias;
        uniform float normalBias;
        in vec2 uv;
        out vec4 result;

        float pcf(sampler2D map, vec4 clip) {
            if (clip.w <= 0.0) return -1.0;
            vec3 p = clip.xyz / clip.w * 0.5 + 0.5;
            if (any(lessThan(p, vec3(0.0))) || any(greaterThan(p, vec3(1.0)))) return -1.0;
            vec2 texel = 1.0 / vec2(textureSize(map, 0));
            float visible = 0.0;
            for (int y = -1; y <= 1; ++y) {
                for (int x = -1; x <= 1; ++x) {
                    float d = texture(map, p.xy + vec2(x,y) * texel).r;
                    visible += step(p.z - bias, d);
                }
            }
            return visible / 9.0;
        }

        void main() {
            vec4 world = plane * vec4(uv * 2.0 - 1.0, -normalBias, 1.0);
            float sun = -1.0;
            float spot = -1.0;
            float point = -1.0;
            $tests
            vec3 light = vec3(sun < 0.0 ? 1.0 : sun, max(spot, 0.0), max(point, 0.0));
            result = vec4(vec3(0.1) + light * 0.8, 1.0);
        }
    """.trimIndent()
}

private const val CASTER_VERTEX = """
    #version 410
    layout(location = 0) in vec3 position;
    layout(location = 1) in vec2 uv;
    uniform mat4 light;
    uniform mat4 model;
    out vec2 texCoord;

    void main() {
        gl_Position = light * model * vec4(position, 1.0);
        texCoord = uv;
    }
"""

private const val CASTER_FRAGMENT = """
    #version 410
    uniform sampler2D mask;
    uniform float cutoff;
    in vec2 texCoord;
    out vec4 result;

    void main() {
        if (texture(mask, texCoord).a < cutoff) discard;
        result = vec4(1.0);
    }
"""
