package arc.demo

import arc.graphics.FeaturePolicy
import arc.raytracing.RayHistory
import arc.raytracing.RayTracingGeometry
import arc.raytracing.RayTracingScene
import arc.raytracing.rayTracing
import arc.raytracing.vk.createRoomTracer
import arc.raytracing.vk.vulkanRayTracing
import arc.renderer.Fullscreen
import korlibs.math.geom.Matrix4

private const val SIDE = 256
private const val PIXEL_BYTES = 4 * Float.SIZE_BYTES

fun main() {
    runDemo(configure = { rayTracing(pipeline = FeaturePolicy.REQUIRED) }) {
        val rays = own(device.vulkanRayTracing())
        val program = own(rays.createRoomTracer())
        val room = own(rays.createScene())
        val wall = rayQuad()
        val screen = own(Fullscreen(context, embedded))
        val target = own(device.createStorageImage(SIDE, SIDE))
        val storage = rayStorage(SIDE * SIDE * PIXEL_BYTES)
        val history = RayHistory()
        val parameters = intArrayOf(42, 0, 1, 4, 0f.toBits(), 1)

        onFrame {
            if (frame == 0) room.buildRoom(rays.createGeometry(wall))

            val revision = if (alternate) 1L else 0L
            val key = RayHistory.Key(device.resourceGeneration, SIDE, SIDE, revision)
            parameters[1] = history.begin(key)
            if (verifying) {
                check(parameters[1] == frame % 2 * 16)
                parameters[2] = 16
            }
            parameters[5] = if (alternate) 0 else 1
            program.traceRays(room, target, storage, parameters)
            history.commit(parameters[2])
            screen.draw(Fullscreen.COPY, target)

            val mode = if (alternate) "direct" else "direct + indirect"
            title("$mode   /   ${history.samples} spp   /   Space switches transport and resets history")
        }
    }
}

private fun RayTracingScene.buildRoom(wall: RayTracingGeometry) {
    for (i in 0..1) {
        val d = if (i == 0) -1f else 1f
        add(wall, Matrix4.IDENTITY.translated(0f, 0f, d), 1 + i)
        add(wall, Matrix4.fromRows(
            0f, 0f, 1f, d,
            0f, 1f, 0f, 0f,
            1f, 0f, 0f, 0f,
            0f, 0f, 0f, 1f
        ), 3 + i)
        add(wall, Matrix4.fromRows(
            1f, 0f, 0f, 0f,
            0f, 0f, 1f, d,
            0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f
        ), 5 + i)
    }
    build()
}
