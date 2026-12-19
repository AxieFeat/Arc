package arc.samples

import arc.graphics.BufferUsage
import arc.graphics.IndexedCommands
import arc.graphics.MemoryUsage
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshBounds
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import arc.renderer.Visibility
import arc.renderer.visible
import arc.shader.ShaderInstance
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3
import korlibs.math.geom.Vector4F

private const val ARGUMENTS = "arguments"

private fun GeometrySample.gpuCulling(): Boolean {
    val limits = device.capabilities.geometry
    return instancing && indexed && device.capabilities.compute && limits.maxIndirectDraws > 0 && limits.indirectFirstInstance
}

@Suppress("MagicNumber")
internal fun GeometrySample.visibility() {
    val trees = List(133) { i ->
        val x = ((i % 19) - 9) * 0.18f
        val y = ((i / 19) - 3) * 0.32f
        Matrix4.IDENTITY.translated(x, y, 0f).scaled(0.08f, 0.14f, 1f)
    }
    val bounds = trees.map { m ->
        val center = Vector3(m.v03, m.v13, 0f)
        val half = Vector3(m.v00, m.v11, 0f)
        MeshBounds(center - half, center + half)
    }
    val mesh = if (indexed) {
        Mesh(treeVertices(IntArray(7) { it }), indices(TREE_INDICES, IndexType.UINT16, first = 2))
    } else Mesh(treeVertices(TREE_INDICES))
    val poses = listOf(0f, -0.75f, 0.5f, -3f, 0.125f).map { Matrix4.IDENTITY.translated(it, 0f, 0f) }
    val ids = poses.map { camera -> bounds.indices.filter { bounds[it].visible(camera) } }
    check(ids.first().isNotEmpty() && ids[3].isEmpty())
    report["visible"] = ids.joinToString { it.size.toString() }

    fun program(instanced: Boolean): ShaderInstance {
        val vertex = forestVertex(instanced).replace("out vec4 tint;", "uniform mat4 camera;\nout vec4 tint;")
            .replace("gl_Position = treeMatrix", "gl_Position = camera * treeMatrix")
        return shader(vertex, TREE_FRAGMENT)
    }

    val cpu = program(false)
    fun direct(index: Int, visible: List<Int>, name: String) = render("$name-$index") {
        cpu.bind()
        cpu.setUniform("camera", poses[index])
        for (i in visible) {
            val color = tint(i, false)
            cpu.setUniform("treeMatrix", trees[i])
            cpu.setUniform("treeColor", Vector4F(color.red / 255f, color.green / 255f, color.blue / 255f, 1f))
            context.drawer.draw(mesh)
        }
        cpu.unbind()
    }

    val reference = poses.indices.map { index ->
        val image = direct(index, ids[index], "cpu")
        check(image.pixels.contentEquals(direct(index, trees.indices.toList(), "unculled").pixels))
        image
    }

    val limits = device.capabilities.geometry
    val enabled = gpuCulling()
    report["gpuCulling"] = enabled.toString()
    if (!enabled) return

    val stream = own(InstanceBuffer.create(InstanceFormat.TRANSFORM_COLOR, trees.size, MemoryUsage.STATIC, device))
    stream.update { trees.forEachIndexed { i, model -> add(model, tint(i, false)) } }
    val gpu = program(true)
    fun verify(name: String, compact: Boolean, batch: Int) {
        val visibility = own(Visibility(device, mesh, bounds, compact, batch))
        val output = visibility.arguments
        val audit = buffer(output.size.toInt(), MemoryUsage.READBACK, BufferUsage.TRANSFER_DESTINATION)
        val graph = own(RenderGraph(context) {
            import(ARGUMENTS, output)
            import("screen")
            pass("visibility", emptySet(), ARGUMENTS) { visibility.cull(frame.camera) }
            pass("trees", setOf(ARGUMENTS), "screen") {
                gpu.bind()
                gpu.setUniform("camera", frame.camera)
                visibility.draw(context.drawer, stream)
                gpu.unbind()
            }
        })

        for (i in poses.indices) {
            stats.reset()
            val image = render("$name-$i") {
                graph.execute(RenderFrame(poses[i], width, height))
                // Audit only after all consuming draws have been recorded.
                output.copyTo(audit, output.size)
            }
            check(image.pixels.contentEquals(reference[i].pixels)) { "$name: changed pixels at pose $i" }
            check(audit.read().visibleIds(trees.size) == ids[i]) { "$name: visible IDs at pose $i" }
            check(stats.draws == (trees.size - 1L) / batch + 1)
        }
        report["$name-draws"] = stats.draws.toString()
    }

    verify("single", false, 1)
    if (limits.maxIndirectDraws > 1) verify("multi", false, limits.maxIndirectDraws)
    if (limits.indirectCount && limits.maxIndirectDraws >= trees.size) verify("count", true, limits.maxIndirectDraws)
}

@Suppress("MagicNumber")
private fun ByteArray.visibleIds(capacity: Int): List<Int> {
    val count = intAt(0)
    check(count in 0..capacity)
    val ids = mutableListOf<Int>()
    repeat(count) {
        val offset = 4 + it * IndexedCommands.BYTES
        check(intAt(offset) == TREE_INDICES.size && intAt(offset + 8) == 2)
        if (intAt(offset + 4) == 1) ids.add(intAt(offset + 16))
    }
    return ids.sorted()
}
