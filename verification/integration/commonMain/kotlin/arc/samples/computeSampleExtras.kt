package arc.samples

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.MemoryUsage
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.Mesh
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.renderer.Fullscreen
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import arc.util.Color
import korlibs.math.geom.Matrix4

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.computedForest() {
    val capacity = 10_000
    val mesh = Mesh(treeVertices(TREE_INDICES))
    if (!instancing) return ordinaryForest(mesh)
    val program = shader(forestVertex(true), TREE_FRAGMENT)
    val compute = device.capabilities.compute && instancing
    val storage = if (compute) {
        buffer(capacity * 68, MemoryUsage.DYNAMIC, BufferUsage.VERTEX, BufferUsage.STORAGE)
    } else {
        buffer(capacity * 68, MemoryUsage.DYNAMIC, BufferUsage.VERTEX)
    }
    val stream = own(InstanceBuffer.view(BufferRange(storage), InstanceFormat.TRANSFORM_COLOR, capacity))
    val pipeline = if (compute) {
        own(device.createComputePipeline(FOREST_KERNEL, listOf(ComputeBinding(StorageAccess.WRITE)), 1))
    } else null
    val frame = RenderFrame(Matrix4.IDENTITY, width, height)
    var count = 0
    var gpu = false
    val graph = own(RenderGraph(context) {
        import(INSTANCES, storage)
        import("screen")
        pass("update", emptySet(), INSTANCES) {
            if (gpu && pipeline != null) {
                val range = BufferRange(storage, size = maxOf(1, count) * 68L)
                pipeline.dispatch(listOf(StorageBuffer(range)), (count + 63) / 64, constants = intArrayOf(count))
                stream.publish(count)
            } else {
                stream.update {
                    repeat(count) { i ->
                        add(treeMatrix(i), treeColor(i))
                    }
                }
            }
        }
        pass("forest", setOf(INSTANCES), "screen") {
            if (stream.count > 0) {
                program.bind()
                context.drawer.draw(mesh, instances = stream)
                program.unbind()
            }
        }
    })
    for (n in listOf(0, 1, 63, 64, 65, capacity)) {
        count = n
        gpu = false
        val expected = render("cpu-$n") { graph.execute(frame) }
        check(stream.activeBytes == n * 68)
        if (compute) {
            gpu = true
            stats.reset()
            val image = render("compute-$n") { graph.execute(frame) }
            check(stats.uploadBytes == 0L && image.pixels.contentEquals(expected.pixels)) { "Dispatch mismatch at $n" }
        }
    }
    report["compute"] = compute.toString()
    report["dependencies"] = graph.dump

    if (device.capabilities.storageImages) verifyStorageImage()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private fun GeometrySample.verifyStorageImage() {
    val image = own(device.createStorageImage(8, 8))
    val kernel = own(device.createComputePipeline(IMAGE_KERNEL, listOf(ComputeBinding(StorageAccess.WRITE, image = true))))
    val screen = own(Fullscreen(context, embedded))
    val result = render("storage") {
        kernel.dispatch(listOf(image), 1)
        screen.draw(Fullscreen.COPY, image)
    }
    check(result.argb(width / 2, height / 2) == 0xff00ff00.toInt())
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private fun treeMatrix(index: Int): Matrix4 {
    val x = ((index % 100) * 20 - 990) / 1024f
    val y = ((index / 100) * 20 - 990) / 1024f
    return Matrix4.IDENTITY.translated(x, y, 0f).scaled(9f / 1024f, 9f / 1024f, 1f)
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private fun treeColor(index: Int) = Color.of(index and 255, 200, 80)

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private fun GeometrySample.ordinaryForest(mesh: Mesh) {
    val renderer = own(ForwardRenderer(context, embedded, instancing = false))
    val material = own(Material.unlit())
    for (count in listOf(0, 1, 63, 64, 65, 10_000)) {
        render("ordinary-$count") {
            renderer.render { repeat(count) { draw(mesh, material, treeMatrix(it), treeColor(it)) } }
        }
        check(renderer.statistics.draws == count)
    }
    report["compute"] = "false"
}

private const val INSTANCES = "instances"

private const val FOREST_KERNEL = """
    #version 450
    layout(local_size_x = 64) in;
    layout(std430, binding = 0) writeonly buffer Trees { uint data[]; };
    layout(push_constant) uniform Parameters { uint count; };

    void main() {
        uint i = gl_GlobalInvocationID.x;
        if (i >= count) return;
        uint base = i * 17;
        mat4 tree = mat4(1.0);
        tree[0][0] = 9.0 / 1024.0;
        tree[1][1] = 9.0 / 1024.0;
        tree[3][0] = float(int(i % 100) * 20 - 990) / 1024.0;
        tree[3][1] = float(int(i / 100) * 20 - 990) / 1024.0;
        for (uint j = 0; j < 16; ++j) data[base + j] = floatBitsToUint(tree[j / 4][j % 4]);
        data[base + 16] = 0xff50c800u | (i & 255u);
    }
"""

private const val IMAGE_KERNEL = """
    #version 450
    layout(local_size_x = 8, local_size_y = 8) in;
    layout(rgba8, binding = 0) uniform writeonly image2D destination;

    void main() {
        imageStore(destination, ivec2(gl_GlobalInvocationID.xy), vec4(0.0, 1.0, 0.0, 1.0));
    }
"""
