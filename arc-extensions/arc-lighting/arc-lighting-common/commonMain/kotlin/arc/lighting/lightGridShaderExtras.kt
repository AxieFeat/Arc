package arc.lighting

private const val RECORDS = """
    $LIGHT_TYPE
    layout(std430) readonly buffer Records { Light lights[]; };
"""

private const val DEPTH = """
    float linearDepth(float z, vec2 range) {
        return range.x * range.y / mix(range.y, range.x, z);
    }

    float boundary(float t, vec2 range) {
        float d = range.x * pow(range.y / range.x, t);
        return (range.y - range.x * range.y / d) / (range.y - range.x);
    }
"""

internal const val BUILD_GRID = """
    #version 450
    layout(local_size_x = 64) in;
    $LIGHT_TYPE
    layout(std430, binding = 0) readonly buffer Records { Light lights[]; };
    layout(std430, binding = 1) writeonly buffer Grid { uint cells[]; };
    layout(binding = 2) uniform sampler2D depthMap;

    layout(push_constant) uniform Parameters {
        mat4 camera;
        vec2 range;
        uint capacity;
        uint count;
        uint directional;
        uint perspective;
    };

    shared uint nearest;
    shared uint farthest;
    shared uint total;

    $DEPTH

    bool inside(vec4 plane, vec4 sphere) {
        return dot(plane.xyz, sphere.xyz) + plane.w >= -sphere.w * length(plane.xyz) - 0.00001;
    }

    void main() {
        uvec3 id = gl_WorkGroupID;
        uvec3 groups = gl_NumWorkGroups;
        uint lane = gl_LocalInvocationIndex;
        ivec2 extent = textureSize(depthMap, 0);
        ivec2 begin = ivec2(id.xy) * 16;
        ivec2 end = min(begin + 16, extent);
        if (lane == 0) {
            nearest = floatBitsToUint(1.0);
            farthest = 0;
            total = 0;
        }
        barrier();

        vec2 zr = vec2(id.z, id.z + 1) / float(groups.z);
        if (groups.z == 1) {
            for (uint j = lane; j < 256; j += 64) {
                ivec2 p = begin + ivec2(j % 16, j / 16);
                if (all(lessThan(p, end))) {
                    float d = texelFetch(depthMap, p, 0).r;
                    if (d < 1.0) {
                        atomicMin(nearest, floatBitsToUint(d));
                        atomicMax(farthest, floatBitsToUint(d));
                    }
                }
            }
            barrier();
            zr = vec2(uintBitsToFloat(nearest), uintBitsToFloat(farthest));
        } else if (perspective != 0) {
            zr = vec2(boundary(zr.x, range), boundary(zr.y, range));
        }

        uint cell = (id.z * groups.y + id.y) * groups.x + id.x;
        uint offset = groups.x * groups.y * groups.z * 2 + cell * capacity;
        vec3 lo = vec3(vec2(begin) / vec2(extent), zr.x) * 2.0 - 1.0;
        vec3 hi = vec3(vec2(end) / vec2(extent), zr.y) * 2.0 - 1.0;
        mat4 m = transpose(camera);
        if (zr.x <= zr.y) {
            for (uint i = directional + lane; i < count; i += 64) {
                vec4 s = lights[i].positionRadius;
                if (inside(m[0] - m[3] * lo.x, s) && inside(m[3] * hi.x - m[0], s) &&
                    inside(m[1] - m[3] * lo.y, s) && inside(m[3] * hi.y - m[1], s) &&
                    inside(m[2] - m[3] * lo.z, s) && inside(m[3] * hi.z - m[2], s)) {
                    uint slot = atomicAdd(total, 1);
                    if (slot < capacity) cells[offset + slot] = i;
                }
            }
        }
        barrier();
        if (lane == 0) {
            cells[2 * cell] = offset;
            cells[2 * cell + 1] = total;
        }
    }
"""

private const val GRID_LOOP = """
        vec2 planes = gridRange.xy;
        float z = gl_FragCoord.z;
        if (gridRange.z > 0.0) {
            z = log(linearDepth(z, planes) / planes.x) / log(planes.y / planes.x);
        }
        int slice = clamp(int(z * gridShape.z), 0, int(gridShape.z) - 1);
        ivec2 tile = ivec2(gl_FragCoord.xy) / 16;
        int cell = (slice * int(gridShape.y) + tile.y) * int(gridShape.x) + tile.x;
        int offset = int(cells[2 * cell]);
        int localCount = int(cells[2 * cell + 1]);
        bool overflow = localCount > int(gridShape.w);
        bool full = overflow || reference != 0 || (opacity < 1.0 && gridShape.z == 1.0);
        int limit = full ? lightCount : directional + localCount;
        for (int j = 0; j < limit; ++j) {
            int id = j;
            if (!full && j >= directional) id = int(cells[offset + j - directional]);
            Light light = lights[id];
"""

internal fun gridFragment() = """
    #version 450
    $SURFACE
    $RECORDS
    layout(std430) readonly buffer Grid { uint cells[]; };
    uniform vec4 gridShape;
    uniform vec3 gridRange;
    uniform int lightCount;
    uniform int directional;
    uniform int reference;
    uniform int debugGrid;
    uniform vec3 eye;
    uniform float opacity;
    out vec4 result;
    $DEPTH
    $GEOMETRY

    void main() {
        $SURFACE_INPUT
        ${shading(GRID_LOOP)}
        if (debugGrid != 0) {
            float density = float(localCount) / gridShape.w;
            rgb = overflow ? vec3(1,0,0) : vec3(float(slice) / gridShape.z, density, 0.25);
            if (any(lessThan(mod(gl_FragCoord.xy, 16.0), vec2(1.0)))) rgb = vec3(1);
        }
        result = vec4(rgb, opacity);
    }
"""
