package arc.raytracing.vk

import arc.raytracing.RayTracingDevice
import arc.raytracing.RayTracingPipelineDescription

/**
 * Diffuse box reference. Bounce iteration stays in the ray generation stage.
 */
fun RayTracingDevice.createRoomTracer() = createPipeline(
    RayTracingPipelineDescription(GENERATION, MISS, CLOSEST, ANY_HIT)
)

private const val HEADER = """
    #version 460
    #extension GL_EXT_ray_tracing : require
"""

private const val MISS = HEADER + """
    layout(location = 0) rayPayloadInEXT vec2 hit;

    void main() {
        hit = vec2(0);
    }
"""

private const val CLOSEST = HEADER + """
    layout(location = 0) rayPayloadInEXT vec2 hit;

    void main() {
        hit = vec2(float(gl_InstanceCustomIndexEXT), gl_HitTEXT);
    }
"""

private const val ANY_HIT = HEADER + """
    hitAttributeEXT vec2 barycentric;

    void main() {
        if (gl_InstanceCustomIndexEXT == 7 && abs(barycentric.y - 0.5) <= 0.08) ignoreIntersectionEXT;
    }
"""

private const val GENERATION = HEADER + """
    layout(binding = 0) uniform accelerationStructureEXT scene;
    layout(binding = 1, rgba8) uniform writeonly image2D destination;
    layout(binding = 2, std430) buffer History { vec4 accumulation[]; };
    layout(location = 0) rayPayloadEXT vec2 hit;
    layout(push_constant) uniform Parameters {
        uint seed;
        uint previous;
        uint samples;
        uint bounces;
        float lightX;
        uint indirectOnly;
    };

    float random(inout uint state) {
        state = state * 747796405u + 2891336453u;
        uint word = ((state >> ((state >> 28u) + 4u)) ^ state) * 277803737u;
        return float(((word >> 22u) ^ word) & 0x00ffffff) / 16777216.0;
    }

    vec3 surface(uint id) {
        if (id == 1) return vec3(0,0,1);
        if (id == 2) return vec3(0,0,-1);
        if (id == 3) return vec3(1,0,0);
        if (id == 4) return vec3(-1,0,0);
        return id == 5 ? vec3(0,1,0) : vec3(0,-1,0);
    }

    vec3 path(vec3 direction, inout uint state) {
        vec3 origin = vec3(0,0,0.94);
        vec3 radiance = vec3(0);
        vec3 throughput = vec3(1);
        for (uint bounce = 0; bounce < min(bounces, 8u); ++bounce) {
            traceRayEXT(scene, 0, 255, 0, 0, 0, origin, 0.0001, direction, 10.0, 0);
            uint id = uint(hit.x);
            if (id == 0) break;
            vec3 normal = surface(id);
            origin += direction * hit.y + normal * 0.001;
            vec3 base = id == 3 ? vec3(0.85,0.12,0.06) : id == 4 ? vec3(0.06,0.65,0.1) : vec3(0.73);
            throughput *= base;
            if (indirectOnly == 0 || bounce > 0) {
                float offsetX = random(state) - 0.5;
                vec3 light = vec3(lightX,0.75,-0.25) + vec3(offsetX, 0, random(state) - 0.5) * 0.4;
                vec3 delta = light - origin;
                float distance = length(delta);
                vec3 L = delta / distance;
                traceRayEXT(scene, gl_RayFlagsTerminateOnFirstHitEXT, 255, 0, 0, 0, origin, 0.0001, L, distance - 0.0001, 0);
                if (hit.x == 0) radiance += throughput * max(dot(L,normal), 0.0) / max(distance * distance, 0.02);
            }
            vec3 x = normalize(cross(normal, abs(normal.y) > 0.5 ? vec3(1,0,0) : vec3(0,1,0)));
            vec3 y = cross(normal,x);
            float a = random(state) * 6.283185;
            float r = sqrt(random(state));
            direction = (x * cos(a) + y * sin(a)) * r + normal * sqrt(max(0.0, 1.0 - r*r));
        }
        return radiance;
    }

    void main() {
        ivec2 pixel = ivec2(gl_LaunchIDEXT.xy);
        uint index = gl_LaunchIDEXT.y * gl_LaunchSizeEXT.x + gl_LaunchIDEXT.x;
        vec3 sum = previous == 0 ? vec3(0) : accumulation[index].rgb;
        for (uint i = 0; i < samples; i++) {
            uint state = seed ^ (index * 1664525u + (previous + i) * 1013904223u);
            float jitterX = random(state);
            vec2 uv = (vec2(pixel) + vec2(jitterX, random(state))) / vec2(gl_LaunchSizeEXT.xy);
            sum += path(normalize(vec3(uv * 2.0 - 1.0, -0.85)), state);
        }
        float weight = float(previous + samples);
        accumulation[index] = vec4(sum, weight);
        vec3 color = sum / weight;
        imageStore(destination, pixel, vec4(sqrt(color / (1.0 + color)),1.0));
    }
"""
