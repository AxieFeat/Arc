package arc.samples

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.CullMode
import arc.graphics.MemoryUsage
import arc.graphics.TextureSampling
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance

private const val STRIDE = 24

@Suppress("MagicNumber")
internal fun GeometrySample.indexedCube(shader: ShaderInstance = shader(CUBE_VERTEX, CUBE_FRAGMENT)) {
    val pixels = ControlFrame(0).texture()
    val texture = own(device.createRgbaTexture(2, 3, pixels))
    val sampler = own(device.createSampler(TextureSampling.NEAREST))
    val order = IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }
    val bias = if (device.capabilities.geometry.baseVertex) 1 else 0
    val vertices = if (indexed) cubeVertices(IntArray(24 + bias) { (it - bias).coerceAtLeast(0) }) else null
    val expanded = cubeVertices(order)
    val variants = if (indexed) {
        val short = indices(order, IndexType.UINT16, first = 2, baseVertex = bias)
        val wide = indices(order, IndexType.UINT32, first = 1, baseVertex = bias)
        check(runCatching { IndexBuffer(wide.range, wide.type, wide.count, 2) }.isFailure)
        listOf(short, wide)
    } else {
        emptyList()
    }

    var previous: ByteArray? = null
    repeat(3) { step ->
        fun frame(index: IndexBuffer?) = render("cube-$step-${index?.type ?: "expanded"}") {
            context.enableDepthTest()
            context.setCull(CullMode.BACK)
            shader.bind()
            shader.setUniform("angle", 0.3f + step * 0.4f)
            shader.setUniform("aspect", aspect)
            shader.setUniform("image", 0)
            context.bindTexture(texture)
            context.bindSampler(sampler)
            if (index == null) context.drawer.draw(expanded) else context.drawer.drawIndexed(checkNotNull(vertices), index)
            shader.unbind()
        }

        val reference = frame(null)
        check(reference.argb(reference.width / 2, reference.height / 2) != 0xff000000.toInt())
        check(!reference.pixels.contentEquals(previous)) { "Cube rotation did not change the image" }
        previous = reference.pixels
        for (index in variants) {
            val actual = frame(index)
            check(actual.pixels.contentEquals(reference.pixels)) { "Mismatch for ${index.type} at step $step" }
        }
    }
    report["cubeFrames"] = stats.draws.toString()
    report["indexTypes"] = variants.joinToString { it.type.name }
    report["firstIndex"] = variants.joinToString { it.firstIndex.toString() }
    report["baseVertex"] = variants.joinToString { it.baseVertex.toString() }
}

@Suppress("MagicNumber")
internal fun GeometrySample.cubeVertices(order: IntArray): VertexBufferView {
    val format = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .add(VertexFormatElement.NORMAL)
        .add(VertexFormatElement.PADDING)
        .build()
    val storage = buffer(order.size * STRIDE, MemoryUsage.STATIC, BufferUsage.VERTEX)
    packed(order.size * STRIDE) { data ->
        order.forEachIndexed { index, vertex ->
            val face = vertex / 4
            val corner = vertex % 4
            val axis = face / 2
            val sign = if (face % 2 == 0) 1 else -1
            val u = if (corner == 1 || corner == 2) 1f else 0f
            val v = if (corner >= 2) 1f else 0f
            val offset = index * STRIDE
            data[offset + axis * 4] = sign * 0.45f
            data[offset + (axis + 1) % 3 * 4] = sign * (u - 0.5f) * 0.9f
            data[offset + (axis + 2) % 3 * 4] = (v - 0.5f) * 0.9f
            data[offset + 12] = u
            data[offset + 16] = 1f - v
            data[offset + 20] = 0
            data[offset + 20 + axis] = (sign * 127).toByte()
        }
        storage.write(data)
    }
    return own(VertexBufferView(BufferRange(storage), format, vertices = order.size))
}

internal val FACE_INDICES = intArrayOf(0, 1, 2, 0, 2, 3)

internal const val CUBE_VERTEX = """
    #version 410
    layout(location = 0) in vec3 position;
    layout(location = 1) in vec2 uv;
    layout(location = 2) in vec3 normal;

    uniform float angle;
    uniform float aspect;

    out vec2 texCoord;
    out float light;

    void main() {
        float c = cos(angle);
        float s = sin(angle);
        mat3 yaw = mat3(c, 0, -s, 0, 1, 0, s, 0, c);
        mat3 pitch = mat3(1, 0, 0, 0, 0.8, 0.6, 0, -0.6, 0.8);
        vec3 p = pitch * yaw * position;
        gl_Position = vec4(p.x / aspect, p.y, -p.z, 1.0);
        texCoord = uv;
        light = 0.45 + 0.55 * abs((pitch * yaw * normal).z);
    }
"""

internal const val CUBE_FRAGMENT = """
    #version 410
    uniform sampler2D image;
    in vec2 texCoord;
    in float light;
    out vec4 fragColor;

    void main() {
        fragColor = vec4(texture(image, texCoord).rgb * light, 1.0);
    }
"""
