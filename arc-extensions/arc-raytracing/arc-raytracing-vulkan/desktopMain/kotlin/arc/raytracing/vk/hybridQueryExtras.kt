package arc.raytracing.vk

import arc.raytracing.RayTracingDevice

/**
 * Orthographic receiver at z=0. Pack two planes of irradiance/depth and normal/confidence records.
 */
fun RayTracingDevice.createHybridQuery() = createQuery(HYBRID_QUERY)

private const val HYBRID_QUERY = """
    #version 460
    #extension GL_EXT_ray_query : require
    layout(local_size_x = 8, local_size_y = 8) in;
    layout(binding = 0) uniform accelerationStructureEXT scene;
    layout(binding = 1, rgba8) uniform writeonly image2D destination;
    struct Record { vec4 light; vec4 normal; };
    layout(std430, binding = 2) buffer History { Record history[]; };
    layout(push_constant) uniform Parameters {
        vec4 pose;
        vec4 previous;
        uint frame;
        uint samples;
        uint seed;
    };

    mat2 rotation(float angle) {
        float c = cos(angle), s = sin(angle);
        return mat2(c,s,-s,c);
    }

    float random(inout uint state) {
        state = state * 1664525u + 1013904223u;
        uint bits = state ^ (state >> 16);
        return float(bits & 0x00ffffffu) / 16777216.0;
    }

    uint trace(vec3 p, vec3 direction, float far, uint mask, out float distance) {
        rayQueryEXT q;
        rayQueryInitializeEXT(q, scene, gl_RayFlagsOpaqueEXT, mask, p, 0.001, direction, far);
        while (rayQueryProceedEXT(q)) {}
        distance = far;
        if (rayQueryGetIntersectionTypeEXT(q, true) == gl_RayQueryCommittedIntersectionNoneEXT) return 0;
        distance = rayQueryGetIntersectionTEXT(q, true);
        return rayQueryGetIntersectionInstanceCustomIndexEXT(q, true);
    }

    void main() {
        ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
        ivec2 extent = imageSize(destination);
        if (any(greaterThanEqual(pixel, extent))) return;
        uint index = pixel.y * extent.x + pixel.x;
        uint size = extent.x * extent.y;
        vec2 uv = (vec2(pixel) + 0.5) / vec2(extent);
        vec2 world = rotation(pose.z) * (uv * 2.0 - 1.0) + pose.xy;
        vec3 p = vec3(world, 0);
        vec3 n = vec3(0,0,1);
        vec3 mirror = reflect(vec3(0,0,-1), n);
        float distance;
        uint reflected = trace(p, mirror, 4.0, 3, distance);
        vec3 color = reflected == 1 ? vec3(0.9,0.28,0.1) : reflected == 2 ? vec3(0.1,0.72,0.91) : vec3(0.8);
        float occlusion = 0;
        uint rng = seed ^ (index * 747796405u + frame * 2891336453u);
        for (uint s = 0; s < samples; s++) {
            float a = random(rng) * 6.283185;
            float radius = sqrt(random(rng));
            vec3 dir = vec3(cos(a) * radius, sin(a) * radius, sqrt(max(0.0, 1.0 - radius * radius)));
            float t;
            if (trace(p, dir, 0.75, 1, t) != 0) occlusion += 1.0 - t / 0.75;
        }
        color *= 1.0 - occlusion / float(samples);

        vec2 oldWorld = world;
        if (reflected == 1) oldWorld.x += previous.w - pose.w;
        vec2 oldUV = rotation(-previous.z) * (oldWorld - previous.xy) * 0.5 + 0.5;
        vec2 motion = oldUV - uv;
        ivec2 center = ivec2(floor((uv + motion) * vec2(extent)));
        uint page = (frame & 1) * size;
        vec3 sum = vec3(0);
        float weight = 0;
        if (frame > 0) {
            for (int y = -1; y <= 1; ++y) {
                for (int x = -1; x <= 1; ++x) {
                    ivec2 q = center + ivec2(x,y);
                    if (any(lessThan(q,ivec2(0))) || any(greaterThanEqual(q, extent))) continue;
                    Record old = history[size - page + q.y * extent.x + q.x];
                    if (abs(old.light.a - distance) > 0.01 || dot(old.normal.xyz, n) < 0.95) continue;
                    float w = (x == 0 && y == 0 ? 4.0 : 1.0) * old.normal.w;
                    sum += clamp(old.light.rgb, color - 0.25, color + 0.25) * w;
                    weight += w;
                }
            }
        }
        if (weight > 0) color = mix(color, sum / weight, min(0.85, weight / (weight + 1.0)));
        history[page + index].light = vec4(color, distance);
        history[page + index].normal = vec4(n, min(1.0, 0.25 + weight / 12.0));
        imageStore(destination, pixel, vec4(color,1));
    }
"""
