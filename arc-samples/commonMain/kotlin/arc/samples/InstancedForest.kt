package arc.samples

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.graphics.RgbaImage
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector4F

private const val SIDE = 100
private const val TREES = SIDE * SIDE
private const val CHANGED = TREES / 2 + SIDE / 2
private const val RECORD = 68

@Suppress("MagicNumber")
internal fun GeometrySample.instancedForest() {
    val expanded = treeVertices(TREE_INDICES)
    if (!instancing || !indexed) {
        drawTrees(Mesh(expanded))
        check(stats.draws == TREES.toLong())
        report["fallbackDraws"] = stats.draws.toString()
        return
    }

    val vertices = treeVertices(IntArray(7) { it })
    val indices = indices(TREE_INDICES, IndexType.UINT16)
    val shader = shader(forestVertex(true), TREE_FRAGMENT)
    val drawer = context.drawer

    val trees = instances(MemoryUsage.STATIC)
    stats.reset()
    trees.populate(false)
    check(stats.uploads == 1L && stats.uploadBytes == TREES.toLong() * RECORD)
    val initial = render("static") {
        shader.bind()
        drawer.drawIndexedInstanced(vertices, indices, trees, count = 0)
        check(runCatching { drawer.drawInstanced(expanded, trees, count = TREES + 1) }.isFailure)
        drawer.drawIndexedInstanced(vertices, indices, trees)
        shader.unbind()
    }
    check(stats.draws == 1L && stats.instances == TREES.toLong())
    check(stats.geometryCacheMisses == 1L)
    report["draws"] = stats.draws.toString()
    report["instances"] = stats.instances.toString()
    report["staticBytes"] = stats.uploadBytes.toString()

    stats.reset()
    check(runCatching { trees.update(0, 2) { add(transform(0), Color.BLACK) } }.isFailure)
    check(stats.uploads == 0L && trees.count == TREES)
    trees.update(CHANGED, 1) { add(transform(CHANGED), Color.WHITE) }
    val changed = render("updated") {
        shader.bind()
        drawer.drawIndexedInstanced(vertices, indices, trees)
        shader.unbind()
    }
    check(stats.draws == 1L && stats.uploadBytes == RECORD.toLong())
    check(stats.geometryCacheMisses == 0L) { "Updating one record rebuilt the geometry cache" }
    report["updateCacheMisses"] = stats.geometryCacheMisses.toString()
    checkChange(initial, changed)
    report["partialBytes"] = stats.uploadBytes.toString()

    checkStream(expanded, changed, shader)
    if (device.capabilities.geometry.firstInstance) {
        val single = render("single") {
            shader.bind()
            drawer.drawIndexedInstanced(vertices, indices, trees, count = 1, firstInstance = CHANGED)
            shader.unbind()
        }
        checkChange(null, single)
    }

    val reference = drawTrees(Mesh(expanded))
    check(stats.draws == TREES.toLong())
    check(reference.pixels.contentEquals(changed.pixels)) { "Fallback differs from the instanced forest" }
    report["fallbackDraws"] = stats.draws.toString()
}

private fun GeometrySample.checkStream(expanded: VertexBufferView, changed: RgbaImage, shader: ShaderInstance) {
    val drawer = context.drawer
    val stream = instances(MemoryUsage.STREAM)
    stats.reset()
    stream.populate(true)
    val streamed = render("stream") {
        shader.bind()
        drawer.drawInstanced(expanded, stream)
        shader.unbind()
    }
    check(stats.draws == 1L && stats.uploads == 1L)
    check(streamed.pixels.contentEquals(changed.pixels)) { "Stream and static instance data disagree" }
    report["streamBytes"] = stats.uploadBytes.toString()
}

private fun GeometrySample.instances(memory: MemoryUsage): InstanceBuffer {
    return own(InstanceBuffer.create(InstanceFormat.TRANSFORM_COLOR, TREES, memory, device))
}

private fun InstanceBuffer.populate(changed: Boolean) = update {
    repeat(TREES) { add(transform(it), tint(it, changed)) }
}

@Suppress("MagicNumber")
private fun checkChange(before: RgbaImage?, after: RgbaImage) {
    var changed = 0
    for (y in 0 until after.height) {
        for (x in 0 until after.width) {
            if ((before?.argb(x, y) ?: 0xff000000.toInt()) == after.argb(x, y)) continue
            check((x + 0.5) * SIDE / after.width in 50.0..51.0 && (y + 0.5) * SIDE / after.height in 50.0..51.0)
            changed++
        }
    }
    check(changed > 0) { "Updating a tree did not affect any pixels" }
}

@Suppress("MagicNumber")
private fun GeometrySample.drawTrees(mesh: Mesh): RgbaImage {
    val shader = shader(forestVertex(false), TREE_FRAGMENT)
    stats.reset()
    return render("ordinary") {
        shader.bind()
        repeat(TREES) {
            val color = tint(it, true)
            shader.setUniform("treeMatrix", transform(it))
            shader.setUniform("treeColor", Vector4F(color.red / 255f, color.green / 255f, color.blue / 255f, 1f))
            context.drawer.draw(mesh)
        }
        shader.unbind()
    }
}

@Suppress("MagicNumber")
internal fun transform(index: Int, side: Int = SIDE): Matrix4 {
    val x = (index % side + 0.5f) * 2f / side - 1f
    val y = 1f - (index / side + 0.5f) * 2f / side
    val scale = 0.93f / side
    return Matrix4.fromRows(
        scale, 0f, 0f, x,
        0f, scale, 0f, y,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )
}

@Suppress("MagicNumber")
internal fun tint(index: Int, changed: Boolean): Color {
    if (changed && index == CHANGED) return Color.WHITE
    return Color.of(20 + index * 71 % 112, 80 + index * 23 % 166, 35 + index * 37 % 80)
}

@Suppress("MagicNumber")
internal fun GeometrySample.treeVertices(order: IntArray): VertexBufferView {
    val xy = floatArrayOf(-0.9f, -0.5f, 0.9f, -0.5f, 0f, 1f, -0.2f, -1f, 0.2f, -1f, 0.2f, -0.5f, -0.2f, -0.5f)
    val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    val storage = buffer(order.size * 12, MemoryUsage.STATIC, BufferUsage.VERTEX)
    packed(storage.size.toInt()) { data ->
        order.forEachIndexed { index, point ->
            data[index * 12] = xy[point * 2]
            data[index * 12 + 4] = xy[point * 2 + 1]
            data[index * 12 + 8] = 0f
        }
        storage.write(data)
    }
    return own(VertexBufferView(BufferRange(storage), format, vertices = order.size))
}

internal val TREE_INDICES = intArrayOf(0, 1, 2, 3, 4, 5, 5, 6, 3)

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
