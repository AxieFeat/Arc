package arc.lighting

import arc.DriverLifetime
import arc.graphics.Attachment
import arc.graphics.BlendState
import arc.graphics.CompareFunction
import arc.graphics.DepthState
import arc.graphics.PixelFormat
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.vertex.Mesh
import arc.renderer.Fullscreen
import arc.renderer.program
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

enum class GBufferView {

    LIGHTING,
    ALBEDO,
    NORMAL,
    MATERIAL,
    DEPTH
}

/**
 * The graph owns the input G-buffer. Resolve writes both the shaded color and depth into
 * the current target, so transparent geometry can use the regular Forward pass afterwards.
 */
class DeferredLighting(private val context: RenderContext, embedded: Boolean = false) : AutoCloseable {

    private val lifetime = DriverLifetime()
    private val records = minOf(context.capabilities.maxUniformBlockSize / ForwardLights.STRIDE, if (embedded) 32 else 256)
    private val fragment = deferredFragment(records)
    private val geometry = lifetime.acquire { program(SURFACE_VERTEX, GBUFFER, embedded) }
    private val surfaces = lifetime.acquire { Surfaces(context) }
    private val screen = lifetime.acquire { Fullscreen(context, embedded) }
    private var lights: ForwardLights? = null

    fun geometry(camera: Matrix4, block: DeferredLighting.() -> Unit) {
        context.beginScopedPass(setOf(0, 1)).use {
            context.setBlend(BlendState.DISABLED)
            context.setDepth(DepthState(true, true))
            context.clearTarget(0f, 0f, 0f, 1f, depth = true)
            geometry.bind()
            geometry.setUniform("camera", camera)
            geometry.setUniform("normalMap", 0)
            geometry.setUniform("baseMap", 1)
            block()
            geometry.unbind()
        }
    }

    fun draw(mesh: Mesh, surface: PbrMaterial, model: Matrix4) {
        surfaces.draw(geometry, mesh, surface, model)
    }

    fun resolve(
        source: RenderTarget,
        scene: Lighting,
        camera: Matrix4,
        eye: Vector3F,
        view: GBufferView = GBufferView.LIGHTING
    ) {
        screen.draw(fragment, source.colorTexture, source.colorTexture(1), source.colorTexture(2), checkNotNull(source.depthTexture)) {
            context.setDepth(DepthState(true, true, CompareFunction.ALWAYS))
            val block = lights ?: lifetime.acquire { ForwardLights(context.device, this) }.also { lights = it }
            block.upload(scene)
            setUniform("eye", eye)
            setUniform("inverseCamera", camera.inverted())
            setUniform("mode", view.ordinal)
        }
    }

    override fun close() = lifetime.close()

    companion object {

        fun attachments(width: Int, height: Int) = Attachment(width, height, format = PixelFormat.RGBA16F, colors = 3)
    }
}

private const val GBUFFER = """
    #version 410
    $SURFACE
    layout(location = 0) out vec4 baseColor;
    layout(location = 1) out vec4 normal;
    layout(location = 2) out vec4 material;

    void main() {
        $SURFACE_INPUT
        baseColor = vec4(base, occlusion);
        normal = vec4(N, roughness);
        material = vec4(emissive, metallic);
    }
"""

private fun deferredFragment(records: Int) = """
    #version 410
    $LIGHT_TYPE
    ${uniformLights(records)}
    uniform sampler2D source0;
    uniform sampler2D source1;
    uniform sampler2D source2;
    uniform sampler2D source3;
    uniform mat4 inverseCamera;
    uniform vec3 eye;
    uniform int mode;
    in vec2 uv;
    out vec4 result;

    $GEOMETRY

    void main() {
        float depth = texture(source3, uv).r;
        gl_FragDepth = depth;
        if (depth >= 1.0) {
            result = vec4(0.0, 0.0, 0.0, 1.0);
            return;
        }
        vec4 position = inverseCamera * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
        vec3 world = position.xyz / position.w;
        vec4 baseColor = texture(source0, uv);
        vec4 normal = texture(source1, uv);
        vec4 material = texture(source2, uv);
        vec3 N = normalize(normal.xyz);
        vec3 base = baseColor.rgb;
        float occlusion = baseColor.a;
        float roughness = normal.w;
        float metallic = material.w;
        vec3 emissive = material.rgb;
        ${shading(FORWARD_LOOP)}
        if (mode == 1) rgb = base;
        if (mode == 2) rgb = N * 0.5 + 0.5;
        if (mode == 3) rgb = vec3(roughness, metallic, occlusion);
        if (mode == 4) rgb = vec3(depth);
        result = vec4(rgb, 1.0);
    }
"""
