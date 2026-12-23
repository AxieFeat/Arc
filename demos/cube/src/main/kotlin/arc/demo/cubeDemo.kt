package arc.demo

import kotlin.math.cos
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

fun main() {
    runDemo {
        val stage = Stage(this)
        stage.skyTop = 0x102C45
        stage.horizon = 0x58ADB6
        val pedestal = sculpt {
            polish = 0.58f
            pillar(-2.72f, 0.22f, 2.43f, 0x102435, 2.54f)
            pillar(-2.5f, 0.07f, 2.54f, 0xFF9B38)
            pillar(-2.43f, 0.14f, 2.54f, 0x143245, 2.38f)
            ring(up * -2.29f, 2.12f, 0.028f, 0xFFCA67)
            ring(up * -2.29f, 1.98f, 0.012f, 0xFFA848)
        }
        val brick = sculpt {
            polish = 0.45f
            roundedCube()
        }
        val core = sculpt {
            glow = 1f
            ball(origin, 0.62f, 0xFFAD44)
        }

        var separation = 0.18f
        var twist = 0.8f
        panel.scene("Clockwork", "TRANSFORMS", "Space   Explode assembly")
        panel.slider("Gap", separation, 0f, 0.45f) { separation = it }
        panel.slider("Layer twist", twist, 0f, 1.6f) { twist = it }
        panel.animation()
        panel.button("Assemble / explode") { alternate = !alternate }

        onFrame { time ->
            val t = time * 0.55f
            val distance = 1f + separation + if (alternate) 0.42f else 0f
            stage.look(0.84f, 0.45f, if (alternate) 12.2f else 10.5f, up * -0.49f)
            stage.power = 3.2f
            stage.render {
                place(pedestal)
                place(core, shadow = false)
                val root = pose(up * (0.12f * sin(t)), t, 0.12f * cos(t))
                for (y in -1..1) {
                    val layer = root * pose(yaw = y * twist * sin(t * 1.25f))
                    for (x in -1..1) {
                        for (z in -1..1) {
                            if (x != 0 || y != 0 || z != 0) {
                                place(brick, layer * pose(V(x.toFloat(), y.toFloat(), z.toFloat()) * distance))
                            }
                        }
                    }
                }
            }

            panel.caption = if (alternate) "Exploded view" else "26 parts   /   3 rotating layers"
        }
    }
}

private fun Sculpture.roundedCube() {
    val axes = listOf(V(1f, 0f, 0f), up, V(0f, 0f, 1f))
    val colors = listOf(0xEC5838, 0xFFF2C4, 0x1DABB3, 0xE84838, 0xECAB35, 0xFD994E)
    val steps = floatArrayOf(-0.49f, -0.45f, -0.38f, 0.38f, 0.45f, 0.49f)
    val order = intArrayOf(0, 1, 2, 2, 3, 0)
    repeat(6) { side ->
        val sign = if (side < 3) 1f else -1f
        val face = axes[side % 3] * (0.49f * sign)
        val a = axes[(side + 1) % 3] * sign
        val b = axes[(side + 2) % 3]
        repeat(5) { i ->
            repeat(5) { j ->
                for (k in order) {
                    val p = face + a * steps[i + if (k == 1 || k == 2) 1 else 0] + b * steps[j + if (k >= 2) 1 else 0]
                    val q = V(p.x.coerceIn(-0.38f, 0.38f), p.y.coerceIn(-0.38f, 0.38f), p.z.coerceIn(-0.38f, 0.38f))
                    val normal = (p - q).normalized()
                    val color = if (i == 2 && j == 2) colors[side] else 0x182535
                    vertex(q + normal * 0.11f, normal, color)
                }
            }
        }
    }
}
