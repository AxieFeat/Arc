package arc.samples

internal fun GeometrySample.stageFragment(table: Boolean, textures: Boolean = false): String {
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

internal const val SURFACE_POINTS = """
    vec4 point(uint index) {
        uint tile = index / 6u;
        uint corner = index % 6u;
        vec2 p = vec2(tile % 8u, tile / 8u);
        p.x += float(corner == 1u || corner == 2u || corner == 3u);
        p.y += float(corner >= 2u && corner <= 4u);
        return vec4(p * 0.25 - 1.0, 0.5, 1);
    }
"""

internal const val SURFACE_VERTEX = """#version 460
    $SURFACE_POINTS
    void main() { gl_Position = point(uint(gl_VertexIndex)); }
"""

internal const val SURFACE_TASK = """#version 460
    #extension GL_EXT_mesh_shader : require
    layout(local_size_x = 1) in;
    taskPayloadSharedEXT uint triangle;
    void main() {
        triangle = gl_WorkGroupID.x;
        EmitMeshTasksEXT(1, 1, 1);
    }
"""

internal const val SURFACE_MESH = """#version 460
    #extension GL_EXT_mesh_shader : require
    layout(local_size_x = 1) in;
    layout(triangles, max_vertices = 3, max_primitives = 1) out;
    taskPayloadSharedEXT uint triangle;
    $SURFACE_POINTS
    void main() {
        SetMeshOutputsEXT(3, 1);
        for (uint i = 0; i < 3; i++) gl_MeshVerticesEXT[i].gl_Position = point(3u * triangle + i);
        gl_PrimitiveTriangleIndicesEXT[0] = uvec3(0, 1, 2);
    }
"""

internal const val SURFACE_GEOMETRY = """#version 460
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

internal const val SURFACE_CONTROL = """#version 460
    layout(vertices = 3) out;
    void main() {
        gl_out[gl_InvocationID].gl_Position = gl_in[gl_InvocationID].gl_Position;
        if (gl_InvocationID == 0) {
            gl_TessLevelInner[0] = 4;
            gl_TessLevelOuter[0] = gl_TessLevelOuter[1] = gl_TessLevelOuter[2] = 4;
        }
    }
"""

internal const val SURFACE_EVALUATE = """#version 460
    layout(triangles, equal_spacing, cw) in;
    void main() {
        gl_Position = gl_in[0].gl_Position * gl_TessCoord.x + gl_in[1].gl_Position * gl_TessCoord.y +
            gl_in[2].gl_Position * gl_TessCoord.z;
    }
"""
