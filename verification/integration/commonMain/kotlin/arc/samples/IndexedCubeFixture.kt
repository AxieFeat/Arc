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

internal fun GeometrySample.indexedCube(shader: ShaderInstance = shader(CUBE_VERTEX, CUBE_FRAGMENT)) {
    IndexedCubeFixture(this, shader).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class IndexedCubeFixture(private val sample: GeometrySample, private val shader: ShaderInstance) {

    private val pixels = ControlFrame(0).texture()
    private val texture = sample.own(sample.device.createRgbaTexture(2, 3, pixels))
    private val sampler = sample.own(sample.device.createSampler(TextureSampling.NEAREST))
    private val order = IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }
    private val bias = if (sample.device.capabilities.geometry.baseVertex) 1 else 0
    private val vertices = if (sample.indexed) sample.cubeVertices(IntArray(24 + bias) { (it - bias).coerceAtLeast(0) }) else null
    private val expanded = sample.cubeVertices(order)
    private val variants = if (sample.indexed) {
        val short = sample.indices(order, IndexType.UINT16, first = 2, baseVertex = bias)
        val wide = sample.indices(order, IndexType.UINT32, first = 1, baseVertex = bias)
        check(runCatching { IndexBuffer(wide.range, wide.type, wide.count, 2) }.isFailure)
        listOf(short, wide)
    } else {
        emptyList()
    }

    fun verify() {
        var previous: ByteArray? = null
        repeat(3) { step ->

            val reference = frame(step, null)
            check(reference.argb(reference.width / 2, reference.height / 2) != 0xff000000.toInt())
            check(!reference.pixels.contentEquals(previous)) { "Cube rotation did not change the image" }
            previous = reference.pixels
            for (index in variants) {
                val actual = frame(step, index)
                check(actual.pixels.contentEquals(reference.pixels)) { "Mismatch for ${index.type} at step $step" }
            }
        }
        sample.report["cubeFrames"] = sample.stats.draws.toString()
        sample.report["indexTypes"] = variants.joinToString { it.type.name }
        sample.report["firstIndex"] = variants.joinToString { it.firstIndex.toString() }
        sample.report["baseVertex"] = variants.joinToString { it.baseVertex.toString() }
    }

    private fun frame(step: Int, index: IndexBuffer?) = sample.render("cube-$step-${index?.type ?: "expanded"}") {
        sample.context.enableDepthTest()
        sample.context.setCull(CullMode.BACK)
        shader.bind()
        shader.setUniform("angle", 0.3f + step * 0.4f)
        shader.setUniform("aspect", sample.aspect)
        shader.setUniform("image", 0)
        sample.context.bindTexture(texture)
        sample.context.bindSampler(sampler)
        if (index == null) sample.context.drawer.draw(expanded) else sample.context.drawer.drawIndexed(checkNotNull(vertices), index)
        shader.unbind()
    }
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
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
