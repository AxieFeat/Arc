package arc.samples

import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.graphics.RgbaImage
import arc.graphics.vertex.Mesh
import arc.lighting.DepthPrepass
import arc.lighting.Directional
import arc.lighting.ForwardMaterial
import arc.lighting.GridView
import arc.lighting.LightGrid
import arc.lighting.Lighting
import arc.lighting.LightingRequest
import arc.lighting.LightingTechnique
import arc.lighting.PbrMaterial
import arc.lighting.Point
import arc.lighting.lighting
import arc.lighting.select
import arc.renderer.Fullscreen
import arc.util.Color
import kotlin.math.abs
import kotlin.time.TimeSource
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import korlibs.math.geom.degrees

private const val WIDTH = 193
private const val HEIGHT = 113
private const val LIGHTS = 2_000

@Suppress("MagicNumber")
internal fun GeometrySample.lightGrid(clustered: Boolean) {
    val mode = if (clustered) LightingTechnique.CLUSTERED else LightingTechnique.FORWARD_PLUS
    val request = LightingRequest(mode, capacity = 192, slices = 8)
    val profile = request.select(device.capabilities, WIDTH, HEIGHT, LIGHTS + 1)
    report["plan"] = profile.toString()
    val fixture = GridFixture(this)
    if (profile.technique == LightingTechnique.FORWARD) {
        fixture.forward()
        return
    }

    fixture.compare(request, false)
    fixture.compare(request.copy(capacity = 1), false, overflow = true)
    if (clustered) {
        fixture.compare(request, true)
        val auto = LightingRequest()
        check(auto.select(device.capabilities, WIDTH, HEIGHT, 3).technique == LightingTechnique.FORWARD)
        check(auto.select(device.capabilities, WIDTH, HEIGHT, LIGHTS).technique == LightingTechnique.CLUSTERED)
    }
}

@Suppress("MagicNumber")
private class GridFixture(private val sample: GeometrySample) {

    private val context = sample.context
    private val depth = sample.own(sample.device.createRenderTarget(WIDTH, HEIGHT, true))
    private val output = sample.own(sample.device.createRenderTarget(WIDTH, HEIGHT, true))
    private val screen = sample.own(Fullscreen(context, sample.embedded))
    private val cube = Mesh(sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    private val stone = PbrMaterial(Vector3F(0.7f, 0.6f, 0.5f))
    private val glass = PbrMaterial(Vector3F(0.1f, 0.55f, 0.8f))
    private val origin = Vector3F(0f, 0f, 0f)

    private fun torches(z: Float): Lighting = lighting {
        val sign = if (z < -1f) 1f else -1f
        add(Directional(Vector3F(0f, 0f, -sign), intensity = 0.4f))
        repeat(LIGHTS) { i ->
            val x = ((i % 50) - 24.5f) * 0.044f
            val y = ((i / 50) - 19.5f) * 0.056f
            val point = Vector3F(x, y, z + sign * (if (i % 3 == 0) 0.7f else 0.17f))
            add(Point(point, 0.18f, tint(i, false), 0.7f))
        }
    }

    private fun frame(name: String, draw: () -> Unit) = sample.render(name) {
        context.beginScopedPass(setOf(0, 1)).use {
            context.bindTarget(output)
            context.setViewport(0, 0, WIDTH, HEIGHT)
            context.clearTarget(0f, 0f, 0f, 1f, depth = true)
            draw()
        }
        screen.draw(Fullscreen.COPY, output.colorTexture)
    }

    fun forward() {
        val forward = sample.own(ForwardMaterial(context, sample.embedded))
        val scene = torches(0.4f)
        val result = frame("fallback") {
            forward.render(scene, Matrix4.IDENTITY, Vector3F(0f, 0f, -1f)) {
                draw(cube, stone, Matrix4.IDENTITY.translated(0f, 0f, 0.4f))
            }
        }
        check(result.argb(sample.width / 2, sample.height / 2) != 0xff000000.toInt())
        sample.report["dropped"] = forward.lights.dropped.toString()
    }

    fun compare(request: LightingRequest, perspective: Boolean, overflow: Boolean = false) {
        val z = if (perspective) -2f else 0.4f
        var scene = torches(z)
        val view = if (perspective) {
            GridView(Matrix4.perspective(65.degrees, WIDTH.toFloat() / HEIGHT, 0.1f, 8f), origin, 0.1f, 8f, true)
        } else GridView(Matrix4.IDENTITY, Vector3F(0f, 0f, -1f), 0.1f, 8f, false)
        val model = Matrix4.IDENTITY.translated(0f, 0f, z).scaled(2.4f, 2.4f, 0.2f)
        val window = Matrix4.IDENTITY.translated(0.25f, 0f, z + (if (perspective) 0.6f else -0.6f)).scaled(0.8f, 1.4f, 0.04f)
        val prepass = sample.own(DepthPrepass(context))
        val grid = sample.own(LightGrid(context, request, WIDTH, HEIGHT, scene.lights.size))
        val bytes = grid.cells * 8
        val audit = sample.buffer(bytes, MemoryUsage.READBACK, BufferUsage.TRANSFER_DESTINATION)
        val tag = if (overflow) "overflow" else if (perspective) "perspective" else "orthographic"

        fun capture(suffix: String, reference: Boolean = false, debug: Boolean = false) = frame("$tag-$suffix") {
            prepass.render(depth, view.camera) { draw(cube, model) }
            grid.prepare(scene, view, depth)
            grid.render(debug, reference) {
                draw(cube, stone, model)
                draw(cube, glass, window, 0.4f)
            }
            if (debug) grid.lists.copyTo(audit, bytes.toLong())
        }

        val expected = capture("all", reference = true)
        val actual = capture("grid")
        check(grid.uploadedBytes == 0)
        val difference = expected.channelError(actual)
        check(difference <= 1) { "$tag: maximum lighting error $difference" }
        check(!actual.pixels.contentEquals(capture("debug", debug = true).pixels))
        val headers = audit.read()
        val counts = List(grid.cells) { i -> headers.intAt(i * 8 + 4) }
        val exceeded = counts.count { it > request.capacity }
        check(counts.max() > 0 && counts.max() <= LIGHTS && (exceeded > 0) == overflow) { "$tag: ${counts.max()}, $exceeded" }
        sample.report["$tag-max"] = counts.max().toString()
        sample.report["$tag-overflow"] = exceeded.toString()
        sample.report["$tag-error"] = difference.toString()
        if (!overflow) {
            val times = LongArray(20)
            repeat(times.size) { i ->
                context.beginFrame()
                try {
                    prepass.render(depth, view.camera) { draw(cube, model) }
                    val start = TimeSource.Monotonic.markNow()
                    grid.prepare(scene, view, depth)
                    times[i] = start.elapsedNow().inWholeNanoseconds
                } finally {
                    context.endFrame()
                }
            }
            sample.report["$tag-prepare-p95-ns"] = times.sorted()[18].toString()
        }

        scene[1] = Point(origin, 0.1f, Color.RED)
        capture("edited")
        check(grid.uploadedBytes == 48)
        if (perspective) {
            scene = lighting {
                add(Point(Vector3F(0f, 0f, -0.1f), 0.3f))
                add(Point(Vector3F(0f, 0f, -8f), 0.5f))
                add(Point(Vector3F(0f, 0f, -1.6f), 1f))
            }
            val small = capture("three-all", reference = true)
            check(small.channelError(capture("three")) <= 1)
            check(!small.pixels.contentEquals(actual.pixels))
        }
    }
}

@Suppress("MagicNumber")
internal fun RgbaImage.channelError(other: RgbaImage): Int {
    require(width == other.width && height == other.height)
    return pixels.indices.maxOf { abs((pixels[it].toInt() and 255) - (other.pixels[it].toInt() and 255)) }
}

@Suppress("MagicNumber")
internal fun ByteArray.intAt(offset: Int): Int {
    var result = 0
    repeat(4) { result = result or ((get(offset + it).toInt() and 255) shl (it * 8)) }
    return result
}
