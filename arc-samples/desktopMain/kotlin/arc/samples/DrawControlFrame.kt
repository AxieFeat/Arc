package arc.samples

import arc.asset.asRuntimeAsset
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.graphics.RenderContext
import arc.graphics.TextureSampling
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance

internal fun ControlFrame.render(context: RenderContext) {
    val vertex = VERTEX_SHADER.trimIndent().asRuntimeAsset()
    val fragment = FRAGMENT_SHADER.trimIndent().asRuntimeAsset()

    ShaderInstance.of(vertex, fragment).use { shader ->
        shader.compileShaders()

        context.createRgbaTexture(ControlFrame.WIDTH, ControlFrame.HEIGHT, texture()).use { texture ->
            context.createSampler(TextureSampling.NEAREST).use { sampler ->
                createVertices(context.drawer).use { vertices ->
                    context.beginFrame()
                    try {
                        shader.bind()
                        shader.setUniform("image", 0)
                        context.bindTexture(texture)
                        context.bindSampler(sampler)

                        context.drawer.draw(vertices)
                    } finally {
                        context.bindSampler(null)
                        context.endFrame()
                    }
                }
            }
        }
    }
}

@Suppress("MagicNumber")
private fun ControlFrame.createVertices(drawer: Drawer): VertexBuffer {
    val format = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .add(VertexFormatElement.COLOR)
        .build()

    return drawer.begin(DrawerMode.TRIANGLES, format).use { buffer ->
        // Alpha selects the texture or a solid vertex color within the same draw.
        for (vertex in background) {
            buffer.addVertex(vertex.x, vertex.y, 0f)
                .setTexture(vertex.u, vertex.v)
                .setColor(0, 0, 0, 0)
        }

        val color = ControlFrame.TRIANGLE_COLOR
        for (vertex in triangle) {
            buffer.addVertex(vertex.x, vertex.y, 0f)
                .setTexture(vertex.u, vertex.v)
                .setColor(color ushr 16, color ushr 8 and 0xFF, color and 0xFF, 0xFF)
        }

        buffer.buildArray()
    }
}

private const val VERTEX_SHADER = """
    #version 410

    layout(location = 0) in vec3 position;
    layout(location = 1) in vec2 uv;
    layout(location = 2) in vec4 color;

    out vec2 texCoord;
    out vec4 vertexColor;

    void main() {
        gl_Position = vec4(position, 1.0);
        texCoord = uv;
        vertexColor = color;
    }
"""

private const val FRAGMENT_SHADER = """
    #version 410

    uniform sampler2D image;

    in vec2 texCoord;
    in vec4 vertexColor;
    out vec4 fragColor;

    void main() {
        fragColor = mix(texture(image, texCoord), vertexColor, vertexColor.a);
    }
"""
