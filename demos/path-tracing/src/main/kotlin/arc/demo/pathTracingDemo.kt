package arc.demo

import arc.graphics.FeaturePolicy
import arc.raytracing.RayHistory
import arc.raytracing.RayTracingGeometry
import arc.raytracing.RayTracingPipelineDescription
import arc.raytracing.RayTracingScene
import arc.raytracing.rayTracing
import arc.raytracing.vk.vulkanRayTracing
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F as V

private const val PIXEL_BYTES = 4 * Float.SIZE_BYTES

fun main() {
    runDemo(configure = { rayTracing(pipeline = FeaturePolicy.REQUIRED) }) {
        ownTarget = true
        val rays = own(device.vulkanRayTracing())
        val description = RayTracingPipelineDescription(GENERATION, MISS, CLOSEST)
        val program = own(rays.createPipeline(description))
        val floor = rayQuad()
        val sphere = raySphere()
        val room = own(rays.createScene())
        val raysOut = own(RayOutput(this, PIXEL_BYTES))
        val history = RayHistory()
        val parameters = raysOut.parameters
        val previous = IntArray(parameters.size)
        parameters[0] = 42
        parameters[2] = if (verifying) 48 else 1
        var light = -2f
        var bounces = 4
        var radius = 1.4f
        var revision = 0L
        panel.scene("Cosmonaut", "PATH TRACING", "Space   Toggle indirect light")
        panel.slider("Light X", light, -4f, 4f) { light = it }
        panel.slider("Light radius", radius, 0.1f, 2.8f) { radius = it }
        panel.slider("Path depth", bounces.toFloat(), 2f, 7f, 1f) { bounces = it.toInt() }
        panel.button("Direct / full transport") { alternate = !alternate }
        panel.button("Reset accumulation") { revision++ }

        onFrame {
            if (frame == 0) {
                room.add(rays.createGeometry(floor), Matrix4.IDENTITY.scaled(60f, 1f, 60f), 1)
                room.explorer(rays.createGeometry(sphere))
                room.build()
            }

            camera.track(0.3815f, 0.1921f, 9.168f, up * 2f)
            raysOut.prepare()
            val depth = if (alternate) 1 else bounces
            parameters[3] = depth
            parameters[4] = light.toBits()
            parameters[5] = radius.toBits()
            parameters[6] = panel.offset.toBits()
            parameters[7] = output.aspect.toBits()
            if ((3 until parameters.size).any { previous[it] != parameters[it] }) {
                parameters.copyInto(previous)
                revision++
            }

            val key = RayHistory.Key(device.resourceGeneration, output.width, output.height, revision)
            parameters[1] = history.begin(key)
            if (verifying) check(parameters[1] == frame % 2 * parameters[2])
            program.traceRays(room, raysOut.image, raysOut.storage, parameters)
            output.present(raysOut.image)
            panel.caption = "${history.samples + parameters[2]} spp   /   $depth bounces"
        }

        afterFrame { history.commit(parameters[2]) }
    }
}

private fun RayTracingScene.explorer(orb: RayTracingGeometry) {
    // Keep each instance unique and store the material in its low four bits.
    var index = 1
    val part: (Matrix4, Int) -> Unit = { transform, material ->
        add(orb, transform, (index++ shl 4) or material)
    }

    part(pose(V(0f, 1.18f, 0f)).scaled(0.79f, 0.93f, 0.63f), 3)
    part(pose(V(0f, 1.81f, 0f)).scaled(0.86f, 0.18f, 0.76f), 4)
    part(pose(V(0f, 2.67f, 0f)).scaled(1.3f, 1.19f, 1.15f), 2)
    part(pose(V(0f, 2.64f, 0.42f)).scaled(1.19f, 0.91f, 0.98f), 4)
    part(pose(V(0f, 2.63f, 0.54f)).scaled(1.12f, 0.81f, 0.94f), 5)
    part(pose(V(0.76f, 3.67f, 0f), roll = -0.46f).scaled(0.046f, 0.58f, 0.046f), 4)
    part(pose(V(1f, 4.13f, 0f)).scaled(0.145f, 0.145f, 0.145f), 3)
    for (sign in listOf(-1f, 1f)) {
        part(pose(V(sign * 0.41f, 2.64f, 1.41f)).scaled(0.105f, 0.235f, 0.075f), 6)
        part(pose(V(sign * 1.26f, 2.59f, 0f)).scaled(0.22f, 0.48f, 0.46f), 3)
        part(pose(V(sign * 0.42f, 0.31f, 0.13f)).scaled(0.43f, 0.33f, 0.62f), 4)
        val arm = if (sign < 0f) -0.54f else -1.03f
        val hand = if (sign < 0f) V(-1.22f, 0.76f, 0.04f) else V(1.57f, 1.72f, 0.04f)
        part(pose(V(sign * 0.97f, 1.22f, 0f), roll = arm).scaled(0.25f, 0.64f, 0.25f), 2)
        part(pose(hand).scaled(0.32f, 0.34f, 0.31f), 4)
    }

    part(pose(V(1.78f, 2.53f, 0.14f)).scaled(0.27f, 0.27f, 0.27f), 6)
    part(pose(V(0f, 1.26f, 0.57f)).scaled(0.29f, 0.29f, 0.12f), 4)
    part(pose(V(0f, 1.26f, 0.62f)).scaled(0.22f, 0.22f, 0.11f), 6)
}
