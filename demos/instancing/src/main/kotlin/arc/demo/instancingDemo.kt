package arc.demo

import arc.graphics.MemoryUsage
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import korlibs.math.geom.Vector3F as V

private const val COUNT = 784
private val beacon = V(0.82f, 0f, -0.5f)

fun main() {
    runDemo {
        val stage = Stage(this)
        stage.skyTop = 0x508EBF
        stage.horizon = 0xFFE0A6
        stage.sun = orbit(-0.88f, 0.9f)
        val land = island()
        val pine = sculpt {
            pillar(0f, 0.4f, 0.055f, 0x633924, sides = 5)
            pillar(0.18f, 0.62f, 0.33f, 0x10554E, 0f, 7)
            pillar(0.46f, 0.55f, 0.26f, 0x198369, 0f, 7)
            pillar(0.7f, 0.52f, 0.19f, 0x4FA66F, 0f, 7)
        }
        val random = Random(31)
        val trees = buildList {
            while (size < COUNT) {
                val p = radial(random.nextFloat() * TAU) * (3.85f * sqrt(random.nextFloat()))
                val dx = p.x - beacon.x
                val dz = p.z - beacon.z
                if (dx * dx + dz * dz < 1.05f || channel(p.x, p.z) < 0.19f) continue
                val scale = 0.31f + 0.38f * random.nextFloat()
                add(pose(p + up * (ground(p.x, p.z) - 0.07f), random.nextFloat()).scaled(scale, scale, scale))
            }
        }
        val stream = if (device.capabilities.geometry.instancing) {
            own(InstanceBuffer.create(InstanceFormat.TRANSFORM, COUNT, MemoryUsage.STATIC, device)).apply {
                update {
                    for (model in trees) {
                        add(model)
                    }
                }
            }
        } else null

        val statistics = device.statistics
        val measuring = statistics.enabled
        statistics.enabled = true
        defer { statistics.enabled = measuring }
        var count = COUNT
        panel.scene("North Cape", "INSTANCING", "Space   Switch draw mode")
        panel.slider("Pines", count.toFloat(), 1f, COUNT.toFloat(), 1f) { count = it.toInt() }
        panel.animation()
        panel.button("Batch / individual") { alternate = !alternate }

        onFrame { time ->
            stage.look(0.15f + time * 0.12f, 0.53f, 13.6f, up * 0.68f)
            stage.render(0L) { place(land) }
            val batch = if (alternate) null else stream
            val initialDraws = statistics.draws
            val initialInstances = statistics.instances
            stage.instances(pine, batch, trees, count)
            val calls = statistics.draws - initialDraws
            if (verifying) {
                check(calls == if (batch == null) COUNT.toLong() else 1L)
                check(statistics.instances - initialInstances == COUNT.toLong())
            }

            panel.caption = "$count trees   /   $calls draw${if (calls == 1L) "" else "s"}"
        }
    }
}

private fun channel(x: Float, z: Float) = kotlin.math.abs(x + 1.22f - sin(z * 1.45f) * 0.59f)

private fun ground(x: Float, z: Float): Float {
    val h = 0.31f + 0.12f * sin(x * 2f + z) + 0.19f * cos(z * 1.75f)
    val bank = (channel(x, z) * 2.4f - 0.42f).coerceIn(0f, 1f)
    return (h + 0.6f * (1f - (x * x + z * z) / 16f)) * bank - 0.08f
}

private fun coast(i: Int, j: Int): V {
    val p = radial(TAU * j / 128) * (0.012f + i * 0.082f)
    return p + up * ground(p.x, p.z)
}

private fun Demo.island() = sculpt {
    polish = 0.45f
    pillar(-0.48f, 0.21f, 4.93f, 0x204F67, 5f, 96)
    pillar(-0.27f, 0.3f, 5f, 0x27B6C5, sides = 96)
    polish = 0.1f
    repeat(128) { i ->
        repeat(50) { j ->
            val p = coast(j, i)
            val color = if (j > 45 || p.y < 0.14f) 0xFBD081 else 0x88B75C
            quad(p, coast(j + 1, i), coast(j + 1, i + 1), coast(j, i + 1), color)
        }

        val p = coast(50, i)
        val q = coast(50, i + 1)
        quad(p, V(p.x, 0f, p.z), V(q.x, 0f, q.z), q, 0xAB704B)
    }

    repeat(8) { i ->
        val bottom = 0.49f - i * 0.027f
        val p = beacon + up * (0.4f + 0.36f * i)
        tube(p, p + up * 0.36f, bottom, if (i % 2 == 0) 0xE94D31 else 0xFFF9E6, bottom - 0.027f, 32)
    }
    val top = beacon + up * 3.28f
    tube(top, top + up * 0.14f, 0.5f, 0x22334D)
    tube(top + up * 0.14f, top + up * 0.61f, 0.28f, 0xFFBD48)
    tube(top + up * 0.61f, top + up * 0.95f, 0.46f, 0xB23426, 0f)
    repeat(8) { i ->
        val p = top + radial(i * TAU / 8) * 0.3f
        tube(p, p + up * 0.61f, 0.027f, 0x1C3344, sides = 5)
    }
}
