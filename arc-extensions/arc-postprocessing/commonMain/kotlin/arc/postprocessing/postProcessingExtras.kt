package arc.postprocessing

internal fun shader(body: String, depth: Boolean, probes: Boolean, secondColor: Boolean = false) = """
    #version 410
    uniform sampler2D source0;
    ${if (depth || secondColor) "uniform sampler2D source1;" else ""}
    ${if (probes) PROBES else ""}
    in vec2 uv;
    out vec4 result;

    float luma(vec3 c) {
        return dot(c, vec3(0.299, 0.587, 0.114));
    }

    ${if (depth) SURFACE_DEPTH else ""}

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

private const val SURFACE_DEPTH = """
    // At a silhouette, estimate the depth change from the covered side rather than the far clear plane.
    float surfaceDepthChange(float centerDepth, vec2 inward) {
        float neighborDepth = textureLod(source1, uv + inward, 0.0).r;
        if (!(neighborDepth < 1.0) || neighborDepth == centerDepth) return 0.0;
        float change = neighborDepth - centerDepth;
        vec2 nextUV = uv + 2.0 * inward;
        if (any(lessThan(nextUV, vec2(0.0))) || any(greaterThanEqual(nextUV, vec2(1.0)))) return change;
        float nextDepth = textureLod(source1, nextUV, 0.0).r;
        if (!(nextDepth < 1.0)) return change;
        // A depth step onto another surface must not supply a steep slope. Limit the estimate to the
        // smaller same-sign difference; an isolated texel or a local extremum stays flat.
        float nextChange = nextDepth - neighborDepth;
        if (change * nextChange <= 0.0) return 0.0;
        return abs(change) < abs(nextChange) ? change : nextChange;
    }
"""

private const val DEPTH = """
    float z = texture(source1, uv).r;
    vec3 p = vec3(uv, z) * 2.0 - 1.0;
    // Take derivatives across the whole quad, even when it straddles the clear-depth silhouette.
    vec3 dx = dFdx(p);
    vec3 dy = dFdy(p);
    // Helper lanes past an odd-sized viewport sample clamped edge depth, not another surface point.
    bool onScreen = all(greaterThanEqual(uv, vec2(0.0))) && all(lessThan(uv, vec2(1.0)));
    float coverage = float(z < 1.0 && onScreen);
    vec2 side = sign(vec2(dFdx(coverage), dFdy(coverage)));
    if (!(z < 1.0)) {
        result = vec4(c, 1.0);
        return;
    }
    if (side.x != 0.0) dx.z = 2.0 * side.x * surfaceDepthChange(z, side.x * dx.xy * 0.5);
    if (side.y != 0.0) dy.z = 2.0 * side.y * surfaceDepthChange(z, side.y * dy.xy * 0.5);
    vec3 n = normalize(cross(dy, dx));
    if (n.z > 0.0) n = -n;
"""

internal const val AMBIENT = """
    vec3 R = reflect(vec3(0.0, 0.0, 1.0), n);
    vec2 envUV = vec2(atan(R.z, R.x) * 0.159155 + 0.5, asin(clamp(R.y, -1.0, 1.0)) * 0.31831 + 0.5);
    float probe = 1.0 - smoothstep(0.0, probeRadius, length(p - probeCenter));
    float light = 1.0 - smoothstep(0.0, lightRadius, length(p - lightCenter));
    // Fullscreen binds non-mipmapped samplers. Use level zero explicitly in the covered-fragment branch.
    vec3 env = mix(textureLod(source2, envUV, 0.0).rgb, textureLod(source3, envUV, 0.0).rgb, probe);
    vec3 baked = textureLod(source4, uv, 0.0).rgb;
    c += c * (baked + light * irradiance) + 0.16 * env;
"""

internal const val REFLECTION = AMBIENT + """
    for (int i = 1; i <= 32; ++i) {
        vec3 q = vec3(uv, z) + R * (float(i) / 48.0);
        if (any(lessThan(q, vec3(0.0))) || any(greaterThan(q, vec3(1.0)))) break;
        float diff = q.z - textureLod(source1, q.xy, 0.0).r;
        if (diff >= 0.0 && diff < 0.025 && length(q.xy - uv) > 0.01) {
            c += 0.16 * (textureLod(source0, q.xy, 0.0).rgb - env);
            break;
        }
    }
"""

internal const val SSAO = """
    float occlusion = 0.0;
    for (int i = 0; i < 16; ++i) {
        float a = float(i) * 2.399963;
        vec2 offset = stepUV * vec2(cos(a), sin(a)) * (2.0 + float(i));
        vec3 d = vec3(offset, textureLod(source1, uv + offset, 0.0).r - z) * 2.0;
        occlusion += max(0.0, dot(n, normalize(d)) - 0.05) * (1.0 - smoothstep(0.0, 1.0, length(d)));
    }
    c *= 1.0 - occlusion / 16.0;
"""

internal const val GTAO = """
    float visibility = 0.0;
    for (int i = 0; i < 4; ++i) {
        float a = float(i) * 0.785398;
        vec2 axis = vec2(cos(a), sin(a));
        vec2 horizon = vec2(-1.0);
        for (int j = 1; j <= 6; ++j) {
            vec2 d = axis * stepUV * float(j * 3);
            vec3 v = vec3(d, textureLod(source1, uv + d, 0.0).r - z);
            vec3 w = vec3(-d, textureLod(source1, uv - d, 0.0).r - z);
            vec2 falloff = smoothstep(vec2(0.0), vec2(0.6), vec2(length(v), length(w)));
            horizon = max(horizon, mix(vec2(-normalize(v).z, -normalize(w).z), vec2(-1.0), falloff));
        }
        float tilt = atan(dot(n.xy, axis), -n.z);
        vec2 arc = vec2(1.0, -1.0) * acos(clamp(horizon, -1.0, 1.0));
        arc = clamp(arc, tilt - 1.570796, tilt + 1.570796);
        vec2 area = cos(tilt) + 2.0 * arc * sin(tilt) - cos(2.0 * arc - tilt);
        visibility += clamp((area.x + area.y) * 0.25, 0.0, 1.0);
    }
    c *= visibility * 0.25;
"""

internal const val BLOOM = """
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

// exp(-0.22 * i²) for i = 0..3, normalized by the sum of all seven symmetric taps.
private const val BLOOM_WEIGHTS = """
    const vec4 weights = vec4(0.2694878891, 0.2162690968, 0.1117789713, 0.0372079873);
"""

internal const val BLOOM_HORIZONTAL = BLOOM_WEIGHTS + """
    vec3 glow = max(c - 1.0, vec3(0.0)) * weights.x;
    for (int i = 1; i <= 3; ++i) {
        vec2 offset = vec2(stepUV.x * float(2 * i), 0.0);
        vec3 left = texture(source0, uv - offset).rgb;
        vec3 right = texture(source0, uv + offset).rgb;
        glow += (max(left - 1.0, vec3(0.0)) + max(right - 1.0, vec3(0.0))) * weights[i];
    }
    c = glow;
"""

internal const val BLOOM_VERTICAL = BLOOM_WEIGHTS + """
    vec3 glow = texture(source1, uv).rgb * weights.x;
    for (int i = 1; i <= 3; ++i) {
        vec2 offset = vec2(0.0, stepUV.y * float(2 * i));
        glow += (texture(source1, uv - offset).rgb + texture(source1, uv + offset).rgb) * weights[i];
    }
    c += glow;
"""

internal const val ACES = """
    // The fitted curve is already above white by 8. Bound infinities; invalid and negative light is black.
    c = mix(vec3(0.0), min(c, vec3(8.0)), greaterThan(c, vec3(0.0)));
    c = clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
"""

internal const val FXAA = """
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

internal const val GAMMA = """
    c = mix(12.92 * c, 1.055 * pow(max(c, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
"""
