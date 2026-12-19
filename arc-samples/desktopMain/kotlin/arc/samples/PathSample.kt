package arc.samples

import arc.graphics.BufferUsage
import arc.graphics.FeaturePolicy
import arc.graphics.MemoryUsage
import arc.raytracing.RayHistory
import arc.raytracing.RayMode
import arc.raytracing.RayRequest
import korlibs.math.geom.Matrix4

@Suppress("MagicNumber")
internal fun GeometrySample.pathTracing() {
    val plan = RayRequest(RayMode.PIPELINE).select(device.capabilities, 128, 128)
    report["pipeline"] = plan.toString()
    if (plan.mode != RayMode.PIPELINE) {
        val required = RayRequest(RayMode.PIPELINE, FeaturePolicy.REQUIRED)
        val failure = runCatching { required.select(device.capabilities, 128, 128) }.exceptionOrNull()
        check(failure is IllegalArgumentException && failure.message == plan.reason)
        report["requiredPipelineError"] = plan.reason
        return hybrid()
    }

    val rays = rayDevice()
    val program = own(roomTracer(rays))
    val table = checkNotNull(program.table)
    check(table.stride % table.alignment == 0)
    val room = own(rays.createScene())
    val wall = rayQuad()
    val screen = rayScreen()
    val target = own(device.createStorageImage(128, 128))
    val history = RayHistory()
    val bytes = RoomReference.SIDE * RoomReference.SIDE * RoomReference.STRIDE
    val storage = rayStorage(bytes)
    val audit = buffer(bytes, MemoryUsage.READBACK, BufferUsage.TRANSFER_DESTINATION)
    val seed = System.getProperty("arc.sample.seed", "0").toInt()
    val reference = RoomReference(seed)
    var light = 0f
    var revision = 0L
    var indirect = false
    var initialized = false

    fun capture(name: String, samples: Int) = render(name) {
        if (!initialized) {
            val shape = rays.createGeometry(wall)
            for (i in 0..1) {
                val d = if (i == 0) -1f else 1f
                room.add(shape, Matrix4.IDENTITY.translated(0f, 0f, d), 1 + i)
                room.add(shape, Matrix4.fromRows(
                    0f, 0f, 1f, d,
                    0f, 1f, 0f, 0f,
                    1f, 0f, 0f, 0f,
                    0f, 0f, 0f, 1f
                ), 3 + i)
                room.add(shape, Matrix4.fromRows(
                    1f, 0f, 0f, 0f,
                    0f, 0f, 1f, d,
                    0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 1f
                ), 5 + i)
            }
            room.build()
            initialized = true
        }
        val previous = history.begin(RayHistory.Key(device.resourceGeneration, 128, 128, revision))
        val parameters = intArrayOf(seed, previous, samples, 4, light.toBits(), if (indirect) 1 else 0)
        program.traceRays(room, target, storage, parameters)
        history.commit(samples)
        screen(target)
        storage.copyTo(audit, bytes.toLong())
    }.also {
        val error = reference.error(audit.read(), history.samples, light, indirect)
        report["$name-linearError"] = error.toString()
    }

    val start = capture("one", 1)
    val converged = capture("sixty-four", 63)
    check(history.samples == 64)
    check(!start.pixels.contentEquals(converged.pixels))
    light = -0.5f
    revision++
    val moved = capture("edited", 1)
    check(history.samples == 1 && !start.pixels.contentEquals(moved.pixels))
    light = 0f
    revision++
    check(capture("reset", 1).pixels.contentEquals(start.pixels))
    indirect = true
    revision++
    val indirectLight = capture("indirect", 16)
    check(indirectLight.argb(width / 2, height / 2) != 0xff000000.toInt())
    check(!indirectLight.pixels.contentEquals(converged.pixels))
    report["sbt"] = "stride=${table.stride} alignment=${table.alignment}"
    report["history"] = "samples=64 bounceLimit=4 recursion=1"
}
