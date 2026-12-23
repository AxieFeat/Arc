package arc.samples

import arc.asset.AssetSource
import arc.asset.ImageDecoder
import arc.asset.asRuntimeAsset
import arc.graphics.Camera
import arc.graphics.DeviceResource
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.graphics.RenderContext
import arc.graphics.ResourceDescriptor
import arc.graphics.RgbaImage
import arc.graphics.TextureSampling
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance

/**
 * Upload the static scene once. All draws must finish before the block returns.
 *
 * @param context Render context for the current device generation.
 * @param camera Camera used by this operation.
 * @param es Whether to use the embedded shader profile.
 * @param block Operations to perform within this scope.
 */
internal inline fun ControlFrame.withScene(context: RenderContext, camera: Camera? = null, es: Boolean = false, block: (draw: () -> Unit) -> Unit) {
    val image = RgbaImage(ControlFrame.WIDTH, ControlFrame.HEIGHT, texture())
    DeviceResource(describeScene(image, camera, es)).use { scene ->
        block(scene.get(context)::draw)
    }
}

internal suspend fun ControlFrame.loadScene(source: AssetSource, decoder: ImageDecoder): ResourceDescriptor<ControlScene> {
    val image = decoder.decode(source.read("arc/samples/control.png"))
    require(image.width == ControlFrame.WIDTH && image.height == ControlFrame.HEIGHT) { "Expected a 2 x 3 texture" }

    // Apply the same palette rotation as S01 to the decoded texels.
    val offset = seed.mod(image.width * image.height) * 4
    if (offset == 0) return describeScene(image)

    val rotated = ByteArray(image.pixels.size)
    image.pixels.copyInto(rotated, startIndex = offset)
    image.pixels.copyInto(rotated, rotated.size - offset, endIndex = offset)
    return describeScene(RgbaImage(image.width, image.height, rotated))
}

private fun ControlFrame.describeScene(image: RgbaImage, camera: Camera? = null, es: Boolean = false) = ResourceDescriptor { context, resources ->
    val vertex = vertexShader(camera != null).sampleShader(es)
    val fragment = FRAGMENT_SHADER.sampleShader(es)
    val shader = resources.own(ShaderInstance.of(vertex, fragment))
    shader.compileShaders()

    val texture = resources.own(context.createRgbaTexture(image.width, image.height, image.pixels))
    val sampler = resources.own(context.createSampler(TextureSampling.NEAREST))
    val vertices = resources.own(createVertices(context.drawer))

    ControlScene(context, shader, texture, sampler, vertices, camera)
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun ControlFrame.createVertices(drawer: Drawer): VertexBuffer {
    val format = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .add(VertexFormatElement.COLOR)
        .build()

    val size = (background.size + triangle.size) * format.nextOffset / Float.SIZE_BYTES
    return drawer.begin(DrawerMode.TRIANGLES, format, size).use { buffer ->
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

internal fun String.sampleShader(es: Boolean) = trimIndent().let {
    if (es) it.replace("#version 410", "#version 300 es\nprecision highp float;") else it
}.asRuntimeAsset()

private fun vertexShader(projected: Boolean) = """
    #version 410

    layout(location = 0) in vec3 position;
    layout(location = 1) in vec2 uv;
    layout(location = 2) in vec4 color;

    ${if (projected) "uniform mat4 viewProjection;" else ""}

    out vec2 texCoord;
    out vec4 vertexColor;

    void main() {
        gl_Position = ${if (projected) "viewProjection * " else ""}vec4(position, 1.0);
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
