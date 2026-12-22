#version 410

uniform sampler2D Sampler;

in vec2 texCoord;
in vec4 color;
in vec3 worldPos;
in float rangeToEye;
uniform float daylight;

out vec4 fragColor;

struct Light {
    vec4 color;
    vec4 positionRadius;
    vec4 directionCone;
};

layout(std140) uniform Lights {
    Light lights[16];
};

uniform int lightCount;

vec3 collect_light(vec3 fragPos, vec4 vertex_color) {
    vec3 lightColor = vec3(0.);
    for (int i = 0; i < lightCount; i++) {
        Light l = lights[i];
        if (l.color.w > 0.0) {
            float intensity = smoothstep(0., 1., 1. - distance(l.positionRadius.xyz, fragPos) / l.positionRadius.w);
            lightColor += l.color.rgb * l.color.a * intensity;
        }
    }
    return lightColor;
}

vec3 jodieReinhardTonemap(vec3 c) {
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    vec3 tc = c / (c + 1.0);
    return mix(c / (l + 1.0), tc, tc);
}

vec4 color_light(vec3 pos, vec4 base_color) {
    vec3 lightColor = collect_light(pos, base_color);
    vec3 litColor = base_color.rgb + lightColor;
    vec3 finalColor = jodieReinhardTonemap(litColor);
    return vec4(finalColor, base_color.a) * 1.5f;
}

void main() {
    vec4 texColor = texture(Sampler, texCoord);
    vec4 baseColor = color * texColor;
    vec4 colorLight = color_light(worldPos, baseColor);

    if(colorLight.a <= 0.0) {
        discard;
    }

    vec3 n = abs(normalize(cross(dFdx(worldPos), dFdy(worldPos))));
    float meadow = .5+.5*sin(worldPos.x*.19+sin(worldPos.z*.24));
    vec3 turf = mix(vec3(.29,.64,.41),vec3(.71,.81,.32),meadow);
    vec3 stone = mix(vec3(.53,.32,.28),vec3(.86,.59,.35),n.z);
    vec3 biome = mix(stone,turf,n.y);
    biome = mix(biome,vec3(.97,.78,.42),1.-smoothstep(3.,4.,worldPos.y));
    biome = mix(biome,vec3(.11,.62,.75),1.-smoothstep(2.,2.15,worldPos.y));
    vec3 lit = colorLight.rgb*biome*1.78;
    vec3 night = colorLight.rgb*vec3(.21,.32,.54)+collect_light(worldPos,baseColor)*.62;
    vec3 haze = mix(vec3(.016,.03,.095),vec3(.66,.65,.69),daylight);
    fragColor = vec4(mix(mix(night,lit,daylight),haze,smoothstep(14.,70.,rangeToEye)),1.);
}
