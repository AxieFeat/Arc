package arc.samples

import arc.raytracing.RayHistory
import arc.raytracing.RayMode
import arc.raytracing.RayPlan
import arc.raytracing.RayRequest
import arc.raytracing.RayTracingDevice
import arc.raytracing.RayTracingInstance
import kotlin.time.TimeSource
import korlibs.math.geom.Matrix4

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.hybrid() {
    val limit = System.getProperty("arc.sample.rayBudget")?.toLong()
    val request = if (limit == null) RayRequest(RayMode.QUERY) else RayRequest(RayMode.QUERY, budget = limit)
    val plan = request.select(device.capabilities, 128, 96)
    report["plan"] = plan.toString()
    if (plan.mode != RayMode.QUERY) {
        report["fallback"] = "GTAO, SSR and reflection probe"
        return effects()
    }

    val (next, metrics) = scoped {
        val rays = rayDevice()
        hybridFrames(request, rays) to rays.stats
    }
    check(metrics.accelerationBytes == 0L) { "Hybrid scene retained acceleration structures" }
    report["remainingAccelerationBytes"] = metrics.accelerationBytes.toString()
    if (next.mode != RayMode.QUERY) {
        report["fallback"] = "GTAO, SSR and reflection probe after resize. ${next.reason}"
        effects()
        report["rasterAfterResize"] = "true"
    }
}

private fun GeometrySample.hybridFrames(request: RayRequest, rays: RayTracingDevice): RayPlan {
    return HybridFixture(this, request, rays).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class HybridFixture(
    private val sample: GeometrySample,
    private val request: RayRequest,
    private val rays: RayTracingDevice
) {

    private val scene = sample.own(rays.createScene())
    private val program = sample.own(sample.hybridQuery(rays))
    private val screen = sample.rayScreen()
    private val quad = sample.rayQuad()
    private val history = RayHistory()
    private var extent = 128
    private var image = sample.own(sample.device.createStorageImage(extent, 96))
    private var storage = sample.rayStorage(extent * 96 * 64)
    private var moving: RayTracingInstance? = null
    private var previous = FloatArray(4)
    private val seed = System.getProperty("arc.sample.seed", "0").toInt()

    fun verify(): RayPlan {
        val first = floatArrayOf(0f, 0f, 0f, -0.5f)
        val initial = capture("initial", first)
        val same = capture("stable", first)
        check(history.frames == 2 && !same.pixels.contentEquals(initial.pixels))
        val mirrored = initial.argb(sample.width * 3 / 4, sample.height / 2)
        check((mirrored and 255) > ((mirrored shr 16) and 255) + 100)
        val moved = capture("translation", floatArrayOf(0.06f, 0f, 0f, -0.2f))
        check(!moved.pixels.contentEquals(initial.pixels) && rays.stats.refits == 1)
        capture("rotation", floatArrayOf(0.06f, 0f, 0.4f, -0.2f), samples = 8)
        check(history.frames == 4 && rays.stats.geometryBuilds == 1)
        check(capture("teleport", first, cut = true).pixels.contentEquals(initial.pixels))
        sample.report["refits"] = rays.stats.refits.toString()
        sample.report["scratchBytes"] = rays.stats.scratchBytes.toString()
        extent = 151
        val plan = request.select(sample.device.capabilities, extent, 96)
        sample.report["resizePlan"] = plan.toString()
        if (plan.mode != RayMode.QUERY) return plan

        image.close()
        storage.close()
        image = sample.own(sample.device.createStorageImage(extent, 96))
        storage = sample.rayStorage(extent * 96 * 64)
        capture("resize", first)
        check(history.frames == 1)
        sample.report["refits"] = rays.stats.refits.toString()
        return plan
    }

    private fun capture(name: String, pose: FloatArray, samples: Int = 4, cut: Boolean = false) = sample.render(name) {
        val key = RayHistory.Key(sample.device.resourceGeneration, extent, 96, 0)
        history.begin(key, cut)
        val start = TimeSource.Monotonic.markNow()
        val model = Matrix4.IDENTITY.translated(pose[3], 0f, 0.1f).scaled(0.21f, 0.28f, 1f)
        if (moving == null) {
            val geometry = rays.createGeometry(quad)
            moving = scene.add(geometry, model, 1, 1)
            // The camera is at z=1. The blue panel can only be seen in the mirror.
            scene.add(geometry, Matrix4.IDENTITY.translated(0.5f, 0.25f, 1.6f).scaled(0.22f, 0.4f, 1f), 2, 2)
        } else checkNotNull(moving).transform = model
        scene.update()
        sample.report["$name-record-ns"] = start.elapsedNow().inWholeNanoseconds.toString()
        val constants = IntArray(11)
        repeat(4) {
            constants[it] = pose[it].toBits()
            constants[it + 4] = previous[it].toBits()
        }
        constants[8] = history.frames
        constants[9] = samples
        constants[10] = seed
        program.traceRays(scene, image, storage, constants)
        screen(image)
        previous = pose
        history.commit(samples)
    }
}
