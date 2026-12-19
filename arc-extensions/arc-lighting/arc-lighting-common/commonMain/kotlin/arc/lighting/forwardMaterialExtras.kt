package arc.lighting

import arc.graphics.BlendState
import arc.graphics.DepthState
import arc.graphics.RenderContext
import arc.renderer.Material
import arc.shader.ShaderInstance

fun Material.Companion.pbr(block: PbrBuilder.() -> Unit) = PbrBuilder().apply(block).build()

internal fun RenderContext.setOpacity(shader: ShaderInstance, opacity: Float) {
    require(opacity in 0f..1f)
    setDepth(DepthState(true, opacity == 1f))
    setBlend(if (opacity == 1f) BlendState.DISABLED else BlendState.STRAIGHT_ALPHA)
    shader.setUniform("opacity", opacity)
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
