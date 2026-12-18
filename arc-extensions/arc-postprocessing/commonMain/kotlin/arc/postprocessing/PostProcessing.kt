package arc.postprocessing

import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.renderer.Fullscreen
import arc.renderer.RenderFeature
import arc.renderer.RenderGraphBuilder
import arc.texture.Texture
import korlibs.math.geom.Vector3F

data class ReflectionProbe(val radiance: Texture, val center: Vector3F, val radius: Float)

data class LightProbe(val irradiance: Vector3F, val center: Vector3F, val radius: Float)

/**
 * Borrow linear, prefiltered environment maps and baked diffuse irradiance.
 * The screen-space passes use orthographic camera space, in [-1, 1].
 */
data class Environment(
    val sky: Texture,
    val reflection: ReflectionProbe,
    val light: LightProbe,
    val baked: Texture
)

class PostProcessing(
    private val screen: Fullscreen,
    private val scene: Attachment,
    private val environment: Environment,
    private val effects: Set<Effect>
) : RenderFeature {

    override fun setup(graph: RenderGraphBuilder) {
        val depth = graph.color
        var output = scene.copy(depthStencil = false)
        val hdr = scene.format == PixelFormat.RGBA16F

        fun stage(name: String, body: String, needsDepth: Boolean = false, probes: Boolean = false) {
            val input = graph.color
            val dependencies = if (needsDepth) setOf(input, depth) else setOf(input)
            val fragment = shader(body, needsDepth, probes)
            graph.transient(name, output)
            graph.pass(name, dependencies, name) {
                val color = get(input).colorTexture
                if (probes) {
                    val probe = environment.reflection
                    val light = environment.light
                    screen.draw(
                        fragment, color, checkNotNull(get(depth).depthTexture),
                        environment.sky, probe.radiance, environment.baked
                    ) {
                        setUniform("probeCenter", probe.center)
                        setUniform("probeRadius", probe.radius)
                        setUniform("lightCenter", light.center)
                        setUniform("lightRadius", light.radius)
                        setUniform("irradiance", light.irradiance)
                    }
                } else if (needsDepth) {
                    screen.draw(fragment, color, checkNotNull(get(depth).depthTexture))
                } else {
                    screen.draw(fragment, color)
                }
            }
            graph.color = name
        }

        stage("environment", if (Effect.SSR in effects) REFLECTION else AMBIENT, needsDepth = true, probes = true)
        if (Effect.SSAO in effects) stage("ssao", SSAO, needsDepth = true)
        if (Effect.GTAO in effects) stage("gtao", GTAO, needsDepth = true)
        if (hdr && Effect.BLOOM in effects) stage("bloom", BLOOM)
        output = output.copy(format = PixelFormat.RGBA8)
        if (hdr && Effect.ACES in effects) stage("aces", ACES)
        if (Effect.FXAA in effects) stage("fxaa", FXAA)
        if (Effect.GAMMA in effects) stage("gamma", GAMMA)
    }
}

private fun shader(body: String, depth: Boolean, probes: Boolean) = """
    #version 410
    uniform sampler2D source0;
    ${if (depth) "uniform sampler2D source1;" else ""}
    ${if (probes) PROBES else ""}
    in vec2 uv;
    out vec4 result;

    float luma(vec3 c) {
        return dot(c, vec3(0.299, 0.587, 0.114));
    }

    void main() {
        vec2 stepUV = 1.0 / vec2(textureSize(source0, 0));
        vec3 c = texture(source0, uv).rgb;
        ${if (depth) DEPTH else ""}
        $body
        result = vec4(c, 1.0);
    }
"""

private const val PROBES = """
    uniform sampler2D source2;
    uniform sampler2D source3;
    uniform sampler2D source4;
    uniform vec3 probeCenter;
    uniform float probeRadius;
    uniform vec3 lightCenter;
    uniform float lightRadius;
    uniform vec3 irradiance;
"""

private const val DEPTH = """
    float z = texture(source1, uv).r;
    vec3 p = vec3(uv, z) * 2.0 - 1.0;
    vec3 n = normalize(cross(dFdy(p), dFdx(p)));
    if (n.z > 0.0) n = -n;
"""

private const val AMBIENT = """
    vec3 R = reflect(vec3(0.0, 0.0, 1.0), n);
    vec2 envUV = vec2(atan(R.z, R.x) * 0.159155 + 0.5, asin(clamp(R.y, -1.0, 1.0)) * 0.31831 + 0.5);
    float probe = 1.0 - smoothstep(0.0, probeRadius, length(p - probeCenter));
    float light = 1.0 - smoothstep(0.0, lightRadius, length(p - lightCenter));
    vec3 env = mix(texture(source2, envUV).rgb, texture(source3, envUV).rgb, probe);
    vec3 baked = texture(source4, uv).rgb;
    if (z < 1.0) c += c * (baked + light * irradiance) + 0.16 * env;
"""

private const val REFLECTION = AMBIENT + """
    if (z < 1.0) {
        for (int i = 1; i <= 32; ++i) {
            vec3 q = vec3(uv, z) + R * (float(i) / 48.0);
            if (any(lessThan(q, vec3(0.0))) || any(greaterThan(q, vec3(1.0)))) break;
            float diff = q.z - texture(source1, q.xy).r;
            if (diff >= 0.0 && diff < 0.025 && length(q.xy - uv) > 0.01) {
                c += 0.16 * (texture(source0, q.xy).rgb - env);
                break;
            }
        }
    }
"""

private const val SSAO = """
    float occlusion = 0.0;
    for (int i = 0; i < 16; ++i) {
        float a = float(i) * 2.399963;
        vec2 offset = stepUV * vec2(cos(a), sin(a)) * (2.0 + float(i));
        vec3 d = vec3(offset, texture(source1, uv + offset).r - z) * 2.0;
        occlusion += max(0.0, dot(n, normalize(d)) - 0.05) * (1.0 - smoothstep(0.0, 1.0, length(d)));
    }
    if (z < 1.0) c *= 1.0 - occlusion / 16.0;
"""

private const val GTAO = """
    float visibility = 0.0;
    for (int i = 0; i < 4; ++i) {
        float a = float(i) * 0.785398;
        vec2 axis = vec2(cos(a), sin(a));
        vec2 horizon = vec2(-1.0);
        for (int j = 1; j <= 6; ++j) {
            vec2 d = axis * stepUV * float(j * 3);
            vec3 v = vec3(d, texture(source1, uv + d).r - z);
            vec3 w = vec3(-d, texture(source1, uv - d).r - z);
            vec2 falloff = smoothstep(vec2(0.0), vec2(0.6), vec2(length(v), length(w)));
            horizon = max(horizon, mix(vec2(-normalize(v).z, -normalize(w).z), vec2(-1.0), falloff));
        }
        float tilt = atan(dot(n.xy, axis), -n.z);
        vec2 arc = vec2(1.0, -1.0) * acos(clamp(horizon, -1.0, 1.0));
        arc = clamp(arc, tilt - 1.570796, tilt + 1.570796);
        vec2 area = cos(tilt) + 2.0 * arc * sin(tilt) - cos(2.0 * arc - tilt);
        visibility += clamp((area.x + area.y) * 0.25, 0.0, 1.0);
    }
    if (z < 1.0) c *= visibility * 0.25;
"""

private const val BLOOM = """
    vec3 glow = vec3(0.0);
    float sum = 0.0;
    for (int y = -3; y <= 3; ++y) {
        for (int x = -3; x <= 3; ++x) {
            float weight = exp(-float(x*x + y*y) * 0.22);
            vec3 sampleColor = texture(source0, uv + vec2(x,y) * stepUV * 2.0).rgb;
            glow += max(sampleColor - 1.0, vec3(0.0)) * weight;
            sum += weight;
        }
    }
    c += glow / sum;
"""

private const val ACES = """
    c = clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
"""

private const val FXAA = """
    float nw = luma(texture(source0, uv - stepUV).rgb);
    float ne = luma(texture(source0, uv + vec2(1,-1) * stepUV).rgb);
    float sw = luma(texture(source0, uv + vec2(-1,1) * stepUV).rgb);
    float se = luma(texture(source0, uv + stepUV).rgb);
    float lo = min(luma(c), min(min(nw, ne), min(sw, se)));
    float hi = max(luma(c), max(max(nw, ne), max(sw, se)));
    vec2 dir = vec2(sw + se - nw - ne, nw + sw - ne - se);
    dir = clamp(dir / (min(abs(dir.x), abs(dir.y)) + 0.03125), -8.0, 8.0) * stepUV;
    vec3 a = (texture(source0, uv - dir / 6.0).rgb + texture(source0, uv + dir / 6.0).rgb) * 0.5;
    vec3 b = a * 0.5 + (texture(source0, uv - dir * 0.5).rgb + texture(source0, uv + dir * 0.5).rgb) * 0.25;
    if (hi - lo > max(0.0312, hi * 0.125)) c = luma(b) < lo || luma(b) > hi ? a : b;
"""

private const val GAMMA = """
    c = mix(12.92 * c, 1.055 * pow(max(c, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
"""
