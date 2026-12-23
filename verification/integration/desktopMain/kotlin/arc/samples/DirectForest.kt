package arc.samples

import arc.graphics.PixelRect
import arc.graphics.RenderTarget
import arc.graphics.TextureSampling
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.Mesh
import korlibs.math.geom.Vector2F
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class DirectForest(private val scene: GeometrySample, private val count: Int = FOREST_SIZE) {

    private val side = ceil(sqrt(count.toDouble())).toInt()
    private val transforms = Array(count) { transform(it, side) }
    private val colors = Array(count) { tint(it, false) }

    private val context = scene.context
    private val mesh = Mesh(scene.treeVertices(IntArray(7) { it }), scene.indices(TREE_INDICES, IndexType.UINT16, first = 2))
    private val direct = scene.own(InstanceBuffer.create(InstanceFormat.TRANSFORM_COLOR, count, device = scene.device))
    private val target = scene.own(scene.device.createRenderTarget(scene.width, scene.height))
    private val sampler = scene.own(scene.device.createSampler(TextureSampling.NEAREST))
    private val screen = scene.screenTriangle()
    private val trees = scene.graphicsProgram("trees", mapOf("camera" to 0, "shadow" to 2), TREES_VERTEX, TREE_FRAGMENT)
    private val overlay = scene.graphicsProgram(OVERLAY, mapOf(OVERLAY to 0), SCREEN_VERTEX, SCREEN_FRAGMENT)
    private val gpu = if (scene.device.capabilities.compute && scene.device.capabilities.geometry.maxIndirectDraws > 0 &&
        !java.lang.Boolean.getBoolean("arc.sample.compatible")
    ) ForestCulling(scene, count) {
        for (i in transforms.indices) {
            add(transforms[i], colors[i])
        }
    } else null

    private fun compact(camera: Vector2F) {
        direct.update {
            for (i in transforms.indices) {
                val matrix = transforms[i]
                if (abs(matrix.v03 + camera.x) <= LIMIT && abs(matrix.v13 + camera.y) <= LIMIT) {
                    add(matrix, colors[i])
                }
            }
        }
    }

    fun profile(camera: Vector2F) {
        measure(camera, "cpu", null)
        if (gpu != null) measure(camera, "gpu", gpu)
    }

    private fun measure(camera: Vector2F, path: String, culling: ForestCulling?) {
        val key = "forest-$count-$path"
        scene.stats.reset()
        val frames = scene.profileFrames(key) {
            if (culling == null) compact(camera) else culling.compact(camera)
            draw(camera, culling)
        }
        check(scene.stats.draws == frames * 5L)
        scene.report["$key.draws"] = scene.stats.draws.toString()
        scene.report["$key.uploadBytesPerFrame"] = (scene.stats.uploadBytes / frames).toString()
        scene.report["$key.geometryCacheMisses"] = scene.stats.geometryCacheMisses.toString()
    }

    fun verify(name: String, camera: Vector2F) {
        if (target.width != scene.width || target.height != scene.height) check(target.resize(scene.width, scene.height))
        compact(camera)
        scene.report["$name-visible"] = direct.count.toString()
        scene.report["culling"] = if (gpu == null) "cpu" else "compute + indexed indirect"
        val cpu = scene.render("$name-cpu") { draw(camera, null) }
        check(cpu.argb(cpu.width / 2, cpu.height / 2) == -1)
        if (gpu == null) return

        scene.stats.reset()
        val actual = scene.render("$name-gpu") {
            gpu.compact(camera)
            draw(camera, gpu)
            gpu.copyCount()
        }
        check(actual.pixels.contentEquals(cpu.pixels)) { "Indirect draw changed $name" }
        check(gpu.count() == direct.count)
        check(scene.stats.draws == 5L)
    }

    private fun draw(camera: Vector2F, culling: ForestCulling?) {
        context.beginScopedPass().use {
            context.bindTarget(target)
            context.resetViewport()
            context.clearTarget(0.23f, 0.32f, 0.24f, 1f)
            trees.bind()
            trees.setUniform("camera", camera)
            for (pass in 1 downTo 0) {
                trees.setUniform("shadow", pass.toFloat())
                if (culling == null) context.drawer.draw(mesh, instances = direct)
                else culling.draw(mesh)
            }
        }
        resolve(target)
    }

    private fun resolve(image: RenderTarget) {
        overlay.bind()
        overlay.setUniform("image", 0)
        overlay.setUniform(OVERLAY, 0f)
        context.bindSampler(sampler)
        context.bindTexture(image.colorTexture)
        context.drawer.draw(screen)
        val x = image.width / 2
        val y = image.height / 2
        context.beginScopedPass().use {
            overlay.setUniform(OVERLAY, 1f)
            context.setScissor(PixelRect(x - 8, y - 1, 17, 3))
            context.drawer.draw(screen)
            context.setScissor(PixelRect(x - 1, y - 8, 3, 17))
            context.drawer.draw(screen)
        }
    }
}
