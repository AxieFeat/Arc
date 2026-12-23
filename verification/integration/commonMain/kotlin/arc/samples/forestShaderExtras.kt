package arc.samples

internal fun forestVertex(instanced: Boolean) = """
    #version 410
    layout(location = 0) in vec3 position;
    ${if (instanced) "layout(location = 1) in" else "uniform"} mat4 treeMatrix;
    ${if (instanced) "layout(location = 5) in" else "uniform"} vec4 treeColor;
    out vec4 tint;

    void main() {
        gl_Position = treeMatrix * vec4(position, 1.0);
        tint = treeColor;
    }
"""

internal const val TREE_FRAGMENT = """
    #version 410
    in vec4 tint;
    out vec4 fragColor;

    void main() {
        fragColor = tint;
    }
"""
