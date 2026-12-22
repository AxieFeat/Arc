package arc.demo

import arc.graphics.Attachment
import arc.graphics.TextureSampling
import arc.renderer.Fullscreen
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import korlibs.math.geom.Vector3F as V

fun main() {
    runDemo {
        ownTarget = true
        val stage = Stage(this)
        stage.skyTop = 0x020721
        stage.horizon = 0x332555
        stage.stars = 1.36f
        stage.sun = orbit(-1.04f, 0.6f)
        val gasGiant = planet()
        val rings = sculpt {
            val random = Random(34)
            val palette = listOf(0xBE83CA, 0xF9B277, 0xEE7F61, 0xFFDE9C)
            repeat(28) { i ->
                if (i in 8..10 || i == 22) return@repeat
                glow = random.nextFloat() * 0.65f
                ring(origin, 2.19f + i * 0.046f, 0.012f + 0.01f * random.nextFloat(), palette.random(random), steps = 128)
            }
            repeat(300) {
                val p = radial(random.nextFloat() * TAU) * (3.53f + random.nextFloat() * 0.63f)
                ball(p + up * (random.nextFloat() - 0.5f) * 0.22f, 0.012f + random.nextFloat() * 0.035f, palette.random(random), 6)
            }
        }
        val moon = sculpt {
            ball(origin, 0.41f, 0x6B81CC, 32)
            ring(origin, 0.51f, 0.025f, 0x99E7FF)
        }
        var bloom = 1.32f
        var tilt = -0.29f
        panel.scene("Periapsis", "RENDER GRAPH", "Space   Bypass bloom")
        panel.slider("Bloom gain", bloom, 0f, 2.5f) { bloom = it }
        panel.slider("Ring tilt", tilt, -0.63f, 0.63f) { tilt = it }
        panel.animation()
        panel.button("Toggle bloom") { alternate = !alternate }

        val screen = own(Fullscreen(context, embedded))
        val linear = own(device.createSampler(TextureSampling.LINEAR))
        val graph = own(RenderGraph(context) {
            import("screen")
            transient("world", Attachment(output.width, output.height))
            transient("glow", Attachment(maxOf(1, output.width / 3), maxOf(1, output.height / 3), depthStencil = false))
            pass("geometry", emptySet(), "world") {
                context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                stage.render {
                    place(gasGiant, pose(roll = tilt))
                    place(rings, pose(roll = tilt))
                    place(moon, frame.camera)
                }
            }
            pass("highlight spread", setOf("world"), "glow") {
                screen.draw(BLOOM, get("world").colorTexture)
            }
        })

        var width = 0
        var height = 0
        var previous: Boolean? = null
        onFrame { time ->
            if (width != output.width || height != output.height) {
                width = output.width
                height = output.height
                graph.invalidate()
            }
            if (previous != alternate) {
                val bypass = alternate
                graph.compose {
                    val inputs = if (bypass) setOf("world") else setOf("world", "glow")
                    pass("present", inputs, "screen") {
                        val scene = get("world").colorTexture
                        if (bypass) output.present(scene)
                        else screen.draw(COMBINE, scene, get("glow").colorTexture) {
                            context.bindSampler(linear, 0)
                            context.bindSampler(linear, 1)
                            setUniform("gain", bloom)
                        }
                    }
                }
                previous = alternate
            }

            val a = time * 0.34f
            stage.look(0.29f, 0.28f, 10.1f)
            val p = V(cos(a) * 3.46f, sin(a) * 2.41f, sin(a) * 1.55f)
            graph.execute(RenderFrame(pose(p, a, -tilt), width, height))
            val count = if (alternate) 2 else 3
            if (verifying) check(graph.dump.lines().size == count)
            panel.caption = "$count passes   /   ${graph.temporaryBytes / 1024} KiB"
        }
    }
}

private fun Demo.planet() = sculpt {
    val palette = listOf(0xBB4961, 0xF8936A, 0xF9BC76, 0xEDA36B, 0xF5A272, 0xF78868, 0xCD5061, 0x943761)
    val corners = intArrayOf(0, 1, 2, 2, 3, 0)
    polish = 0.06f
    repeat(80) { j ->
        val color = palette[(j / 2 + j / 5) % palette.size]
        repeat(96) { i ->
            for (k in corners) {
                val a = (i + if (k == 1 || k == 2) 1 else 0) * TAU / 96
                val b = ((j + if (k >= 2) 1 else 0) / 80f - 0.5f) * TAU * 0.5f
                val theta = b + cos(b) * 0.026f * sin(a * 5 + b * 3)
                val n = radial(a) * cos(theta) + up * sin(theta)
                vertex(n * 1.79f, n, color)
            }
        }
    }
}

private const val BLOOM = """
    #version 410
    uniform sampler2D source0;
    in vec2 uv;
    out vec4 result;

    void main() {
        vec3 glow = vec3(0);
        for (int i=0;i<32;++i) {
            float a = float(i) * 2.39996;
            vec2 d = vec2(cos(a)*.625,sin(a)) * sqrt(float(i)) * .007;
            vec3 c = texture(source0,uv+d).rgb;
            glow += c * smoothstep(.55,1.,max(c.r,max(c.g,c.b)));
        }
        result = vec4(glow/32.,1);
    }
"""

private const val COMBINE = """
    #version 410
    uniform sampler2D source0;
    uniform sampler2D source1;
    uniform float gain;
    in vec2 uv;
    out vec4 result;

    void main() {
        vec3 base = texture(source0,uv).rgb;
        vec3 glow = texture(source1,uv).rgb;
        result = vec4(base + gain * glow * (1.-base),1.);
    }
"""
