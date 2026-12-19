package arc.lighting

internal fun shadowReceiver(config: ShadowBudget): String {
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

internal const val CASTER_VERTEX = """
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

internal const val CASTER_FRAGMENT = """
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
