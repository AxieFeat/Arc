package arc.samples

import arc.graphics.RgbaImage
import arc.graphics.SurfaceData
import arc.graphics.SurfaceStages

@Suppress("MagicNumber")
internal fun GeometrySample.stageVariants() {
    val caps = device.capabilities.stages
    report["stages"] = caps.toString()
    if (!caps.procedural) {
        report["fallback"] = "S21 ordinary geometry"
        return visibility()
    }

    val materials = 4
    val ordinary = SurfaceStages(fragment(false), vertex = VERTEX)
    val expected = variant("ordinary", ordinary)
    if (caps.subgroupArithmetic) variant("subgroup", ordinary, expected)
    if (caps.storageTable && device.capabilities.maxStorageBuffers > materials) {
        variant("table", ordinary.copy(fragment = fragment(true)), expected, true)
    }
    if (caps.textureTable && device.capabilities.maxTextureUnits >= materials) {
        variant("textures", ordinary.copy(fragment = fragment(false, textures = true)), expected)
    }
    if (caps.computeQueue) variant("queue", ordinary, expected)
    val changed = animated("dynamic", ordinary, expected)
    if (caps.subgroupArithmetic) animated("dynamicSubgroup", ordinary, expected, changed)
    if (caps.computeQueue) animated("dynamicQueue", ordinary, expected, changed)
    if (caps.geometry) variant("geometry", ordinary.copy(geometry = GEOMETRY), expected)
    if (caps.tessellation) variant("patch", ordinary.copy(control = CONTROL, evaluation = EVALUATE), expected)
    if (caps.taskMesh && caps.maxTaskGroups >= 128) variant("mesh", SurfaceStages(fragment(false), task = TASK, mesh = MESH), expected)
}

@Suppress("MagicNumber")
private fun GeometrySample.variant(
    name: String,
    stages: SurfaceStages,
    expected: RgbaImage? = null,
    table: Boolean = false
): RgbaImage {
    val palette = palette()
    val colors = if (table) palette.map { intArrayOf(it) } else listOf(palette)
    val textures = if (name == "textures") palette.map { rgba ->
        RgbaImage(1, 1, ByteArray(4) { (rgba ushr (8 * it)).toByte() })
    } else emptyList()
    val data = SurfaceData(lighting(name == "subgroup"), 64, 64, colors, name == "queue", textures)
    val surface = own(device.createSurfaceProgram(stages, data))
    stats.reset()
    val image = render(name) { surface.draw(128) }
    check(image.pixels.indices.any { it % 4 == 0 && image.pixels[it] != 0.toByte() })
    if (expected != null) check(image.pixels.contentEquals(expected.pixels)) { "$name differs from vertex reference" }
    val frames = profileFrames(name) { surface.draw(128) }
    check(stats.draws == 1L + frames)
    report["$name.payloadBytes"] = ((data.words + palette.size + textures.size) * 4).toString()
    report["$name.allocatedBytes"] = surface.allocatedBytes.toString()
    report["$name.dispatches"] = "1"
    report["$name.draws"] = stats.draws.toString()
    return image
}

@Suppress("MagicNumber")
private fun palette() = intArrayOf(0xff339944.toInt(), 0xffca7641.toInt(), 0xff4088da.toInt(), 0xff71bdae.toInt())

@Suppress("MagicNumber")
private fun GeometrySample.animated(
    name: String,
    stages: SurfaceStages,
    expected: RgbaImage,
    changed: RgbaImage? = null
): RgbaImage {
    val data = SurfaceData(
        lighting(name == "dynamicSubgroup", dynamic = true), 64, 64, listOf(palette()),
        separateQueue = name == "dynamicQueue", parameterWords = 1
    )
    val surface = own(device.createSurfaceProgram(stages, data))
    val parameters = IntArray(1)
    var updates = 0

    fun draw(radiusSquared: Float) {
        parameters[0] = radiusSquared.toBits()
        surface.update(parameters)
        surface.draw(128)
        updates++
    }

    stats.reset()
    val start = render(name) { draw(8f) }
    val next = render("$name-changed") { draw(4f) }
    val reset = render("$name-reset") { draw(8f) }
    check(start.pixels.contentEquals(expected.pixels) && reset.pixels.contentEquals(start.pixels))
    check(!next.pixels.contentEquals(start.pixels))
    check(changed == null || next.pixels.contentEquals(changed.pixels))

    val frames = profileFrames(name) { draw(if (updates % 2 == 0) 8f else 4f) }
    check(stats.draws == 3L + frames && updates == frames + 3)
    report["$name.allocatedBytes"] = surface.allocatedBytes.toString()
    report["$name.draws"] = stats.draws.toString()
    report["$name.dispatches"] = updates.toString()
    return next
}

private fun lighting(subgroup: Boolean, dynamic: Boolean = false) = """
    #version 460
    ${if (subgroup) "#extension GL_KHR_shader_subgroup_arithmetic : require" else ""}
    ${if (dynamic) "layout(push_constant) uniform Parameters { float radiusSquared; };" else "const float radiusSquared = 8.0;"}
    layout(local_size_x = 64) in;
    layout(std430, binding = 0) writeonly buffer Lighting { uint cells[]; };
    shared uint total;

    void main() {
        uint cell = gl_WorkGroupID.x;
        uint lane = gl_LocalInvocationID.x;
        if (lane == 0) total = 0;
        barrier();
        ivec2 delta = ivec2(cell % 8, cell / 8) - ivec2(lane % 8, lane / 8);
        uint contribution = uint(dot(vec2(delta), vec2(delta)) < radiusSquared);
        ${if (subgroup) "uint sum = subgroupAdd(contribution); if (subgroupElect()) atomicAdd(total, sum);" else "atomicAdd(total, contribution);"}
        barrier();
        if (lane == 0) cells[cell] = total & 3u;
    }
"""

private fun GeometrySample.fragment(table: Boolean, textures: Boolean = false): String {
    val extension = if (table || textures) "#extension GL_EXT_nonuniform_qualifier : require" else ""
    val buffer = if (table) "palette[]" else "palette"
    val read = if (table) "palette[nonuniformEXT(material)].rgba[0]" else "palette.rgba[material]"
    val declaration = if (textures) "layout(binding = 2) uniform sampler2D maps[];" else ""
    val output = if (textures) "textureLod(maps[nonuniformEXT(material)], vec2(0.5), 0.0)" else "unpackUnorm4x8($read)"
    return """
        #version 460
        $extension
        $declaration
        layout(std430, binding = 0) readonly buffer Lighting { uint cells[]; };
        layout(std430, binding = 1) readonly buffer Colors { uint rgba[]; } $buffer;
        layout(location = 0) out vec4 result;

        void main() {
            uvec2 cell = uvec2(gl_FragCoord.xy * 8.0 / vec2($width, $height));
            uint material = cells[cell.y * 8 + cell.x];
            result = $output;
        }
    """
}

private const val POINTS = """
    vec4 point(uint index) {
        uint tile = index / 6u;
        uint corner = index % 6u;
        vec2 p = vec2(tile % 8u, tile / 8u);
        p.x += float(corner == 1u || corner == 2u || corner == 3u);
        p.y += float(corner >= 2u && corner <= 4u);
        return vec4(p * 0.25 - 1.0, 0.5, 1);
    }
"""

private const val VERTEX = """#version 460
    $POINTS
    void main() { gl_Position = point(uint(gl_VertexIndex)); }
"""

private const val TASK = """#version 460
    #extension GL_EXT_mesh_shader : require
    layout(local_size_x = 1) in;
    taskPayloadSharedEXT uint triangle;
    void main() {
        triangle = gl_WorkGroupID.x;
        EmitMeshTasksEXT(1, 1, 1);
    }
"""

private const val MESH = """#version 460
    #extension GL_EXT_mesh_shader : require
    layout(local_size_x = 1) in;
    layout(triangles, max_vertices = 3, max_primitives = 1) out;
    taskPayloadSharedEXT uint triangle;
    $POINTS
    void main() {
        SetMeshOutputsEXT(3, 1);
        for (uint i = 0; i < 3; i++) gl_MeshVerticesEXT[i].gl_Position = point(3u * triangle + i);
        gl_PrimitiveTriangleIndicesEXT[0] = uvec3(0, 1, 2);
    }
"""

private const val GEOMETRY = """#version 460
    layout(triangles) in;
    layout(triangle_strip, max_vertices = 3) out;
    void main() {
        for (int i = 0; i < 3; i++) {
            gl_Position = gl_in[i].gl_Position;
            EmitVertex();
        }
        EndPrimitive();
    }
"""

private const val CONTROL = """#version 460
    layout(vertices = 3) out;
    void main() {
        gl_out[gl_InvocationID].gl_Position = gl_in[gl_InvocationID].gl_Position;
        if (gl_InvocationID == 0) {
            gl_TessLevelInner[0] = 4;
            gl_TessLevelOuter[0] = gl_TessLevelOuter[1] = gl_TessLevelOuter[2] = 4;
        }
    }
"""

private const val EVALUATE = """#version 460
    layout(triangles, equal_spacing, cw) in;
    void main() {
        gl_Position = gl_in[0].gl_Position * gl_TessCoord.x + gl_in[1].gl_Position * gl_TessCoord.y +
            gl_in[2].gl_Position * gl_TessCoord.z;
    }
"""
