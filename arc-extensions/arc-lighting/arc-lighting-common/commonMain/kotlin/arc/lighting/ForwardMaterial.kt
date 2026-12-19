package arc.lighting

import arc.graphics.BlendState
import arc.graphics.DepthState
import arc.graphics.RenderContext
import arc.graphics.vertex.Mesh
import arc.renderer.Material
import arc.shader.ShaderInstance
import arc.renderer.program
import arc.util.Color
import kotlin.math.pow
import arc.texture.Texture
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

data class PbrMaterial(
    val albedo: Vector3F,
    val roughness: Float = 0.6f,
    val metallic: Float = 0f,
    val normal: Texture? = null,
    val texture: Texture? = null,
    val emissive: Vector3F = Vector3F(0f, 0f, 0f),
    val occlusion: Float = 1f
) {

    init {
        require(roughness in 0f..1f && metallic in 0f..1f && occlusion in 0f..1f)
    }
}

class PbrBuilder {

    var color = Color.WHITE
    var albedo: Texture? = null
    var normal: Texture? = null
    var roughness = 0.6f
    var metallic = 0f
    var emissive = Vector3F(0f, 0f, 0f)
    var occlusion = 1f

    @Suppress("MagicNumber")
    internal fun build(): PbrMaterial {
        fun linear(channel: Int): Float {
            val value = channel / 255f
            return if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)
        }

        val base = Vector3F(linear(color.red), linear(color.green), linear(color.blue))
        return PbrMaterial(base, roughness, metallic, normal, albedo, emissive, occlusion)
    }
}

fun Material.Companion.pbr(block: PbrBuilder.() -> Unit) = PbrBuilder().apply(block).build()

class ForwardMaterial(
    private val context: RenderContext,
    embedded: Boolean = false,
    lightBudget: Int = context.device.capabilities.maxUniformBlockSize
) : AutoCloseable {

    private val limit = minOf(context.device.capabilities.maxUniformBlockSize, lightBudget) / ForwardLights.STRIDE
    private val records = limit.coerceIn(1, if (embedded) EMBEDDED_LIGHTS else DESKTOP_LIGHTS)
    private val shader = program(SURFACE_VERTEX, forwardFragment(records), embedded)
    val lights = ForwardLights(context.device, shader, lightBudget)
    private val surfaces = Surfaces(context)

    fun render(scene: Lighting, camera: Matrix4, eye: Vector3F, block: ForwardMaterial.() -> Unit) {
        context.beginScopedPass(setOf(0, 1)).use {
            context.enableDepthTest()
            shader.bind()
            lights.upload(scene)
            shader.setUniform("camera", camera)
            shader.setUniform("eye", eye)
            shader.setUniform("normalMap", 0)
            shader.setUniform("baseMap", 1)
            block()
            shader.unbind()
        }
    }

    fun draw(mesh: Mesh, surface: PbrMaterial, model: Matrix4, opacity: Float = 1f) {
        context.setOpacity(shader, opacity)
        surfaces.draw(shader, mesh, surface, model)
    }

    override fun close() {
        lights.close()
        surfaces.close()
        shader.cleanup()
    }

    companion object {

        private const val EMBEDDED_LIGHTS = 32
        private const val DESKTOP_LIGHTS = 256
    }
}

internal fun RenderContext.setOpacity(shader: ShaderInstance, opacity: Float) {
    require(opacity in 0f..1f)
    setDepth(DepthState(true, opacity == 1f))
    setBlend(if (opacity == 1f) BlendState.DISABLED else BlendState.STRAIGHT_ALPHA)
    shader.setUniform("opacity", opacity)
}

internal class Surfaces(private val context: RenderContext) : AutoCloseable {

    private val white = context.createRgbaTexture(1, 1, byteArrayOf(-1, -1, -1, -1))
    private val flat = context.createRgbaTexture(1, 1, byteArrayOf(-128, -128, -1, -1))

    fun draw(shader: ShaderInstance, mesh: Mesh, surface: PbrMaterial, model: Matrix4) {
        context.bindTexture(surface.normal ?: flat)
        context.bindTexture(surface.texture ?: white, 1)
        shader.setUniform("emissive", surface.emissive)
        shader.setUniform("occlusion", surface.occlusion)
        shader.setUniform("model", model)
        shader.setUniform("albedo", surface.albedo)
        shader.setUniform("roughness", surface.roughness)
        shader.setUniform("metallic", surface.metallic)
        context.drawer.draw(mesh)
    }

    override fun close() {
        flat.cleanup()
        white.cleanup()
    }
}

internal const val SURFACE_VERTEX = """
    #version 410
    layout(location = 0) in vec3 position;
    layout(location = 1) in vec2 uv;
    layout(location = 2) in vec3 normal;
    uniform mat4 model;
    uniform mat4 camera;
    out vec3 world;
    out vec3 n;
    out vec2 texCoord;

    void main() {
        world = (model * vec4(position, 1.0)).xyz;
        n = transpose(inverse(mat3(model))) * normal;
        texCoord = uv;
        gl_Position = camera * vec4(world, 1.0);
    }
"""

internal const val LIGHT_TYPE = """
    struct Light {
        vec4 color;
        vec4 positionRadius;
        vec4 directionCone;
    };
"""

internal const val SURFACE = """
    uniform sampler2D normalMap;
    uniform sampler2D baseMap;
    uniform vec3 emissive;
    uniform float occlusion;
    uniform vec3 albedo;
    uniform float roughness;
    uniform float metallic;
    in vec3 world;
    in vec3 n;
    in vec2 texCoord;

    vec3 surfaceNormal() {
        vec3 N = normalize(n);
        vec3 x = dFdx(world);
        vec3 y = dFdy(world);
        vec2 s = dFdx(texCoord);
        vec2 t = dFdy(texCoord);
        vec3 T = x * t.y - y * s.y;
        vec3 B = y * s.x - x * t.x;
        if (min(dot(T, T), dot(B, B)) < 1e-14) return N;
        float signUV = sign(s.x * t.y - s.y * t.x);
        mat3 basis = mat3(normalize(T) * signUV, normalize(B) * signUV, N);
        return normalize(basis * (texture(normalMap, texCoord).rgb * 2.0 - 1.0));
    }

"""

internal const val SURFACE_INPUT = """
        vec3 N = surfaceNormal();
        vec3 srgb = texture(baseMap, texCoord).rgb;
        vec3 base = albedo * mix(srgb / 12.92, pow((srgb + 0.055) / 1.055, vec3(2.4)), step(0.04045, srgb));
"""

internal const val FORWARD_LOOP = """
        for (int i = 0; i < lightCount; i++) {
            Light light = lights[i];
"""

internal fun uniformLights(records: Int) = """
    layout(std140) uniform Lights {
        Light lights[$records];
    };
    uniform int lightCount;
"""

internal fun shading(loop: String) = """
        vec3 V = normalize(eye - world);
        float nv = max(dot(N, V), 0.001);
        vec3 f0 = mix(vec3(0.04), base, metallic);
        float a = max(0.0025, roughness * roughness);
        float k = (roughness + 1.0) * (roughness + 1.0) / 8.0;
        vec3 rgb = emissive + 0.025 * base * occlusion;
        $loop
            vec3 delta = light.positionRadius.xyz - world;
            float radius = light.positionRadius.w;
            if (radius > 0.0 && dot(delta, delta) >= radius * radius) continue;
            vec3 L = normalize(radius > 0.0 ? delta : -light.directionCone.xyz);
            float weight = radius > 0.0 ? max(0.0, 1.0 - length(delta) / radius) : 1.0;
            float cone = light.directionCone.w;
            if (cone > -1.0) {
                weight *= smoothstep(cone, cone + 0.04, dot(-L, normalize(light.directionCone.xyz)));
            }
            vec3 H = normalize(L + V);
            float nl = max(dot(N, L), 0.0);
            float nh = max(dot(N, H), 0.0);
            float d = nh * nh * (a * a - 1.0) + 1.0;
            float D = a * a / (3.141593 * d * d);
            float G = geometry(nv, k) * geometry(nl, k);
            vec3 F = f0 + (1.0 - f0) * pow(1.0 - max(dot(V, H), 0.0), 5.0);
            vec3 diffuse = (1.0 - F) * (1.0 - metallic) * base / 3.141593;
            vec3 specular = D * G * F / max(4.0 * nv * nl, 0.001);
            rgb += (diffuse + specular) * light.color.rgb * light.color.a * weight * weight * nl;
        }
"""

internal const val GEOMETRY = """
    float geometry(float cosine, float k) {
        return cosine / (cosine * (1.0 - k) + k);
    }

"""

internal fun forwardFragment(records: Int) = """
    #version 410
    $LIGHT_TYPE
    ${uniformLights(records)}
    $SURFACE
    uniform vec3 eye;
    uniform float opacity;
    out vec4 result;
    $GEOMETRY

    void main() {
        $SURFACE_INPUT
        ${shading(FORWARD_LOOP)}
        result = vec4(rgb, opacity);
    }
"""
