package arc.demo

import kotlin.math.cos
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

fun main() {
    runDemo {
        val stage = Stage(this)
        stage.skyTop = 0x190F37
        stage.horizon = 0x884A72
        stage.stars = 0.6f
        val pedestal = sculpt {
            polish = 0.72f
            pillar(-2.2f, 0.22f, 2.45f, 0x342648, 2.3f, 12)
            pillar(-1.98f, 0.06f, 2.3f, 0xF5AF59, sides = 12)
            pillar(-1.92f, 0.18f, 2.29f, 0x30214A, 2f, 12)
            ring(up * -1.73f, 1.73f, 0.025f, 0xF5B464)
            glow = 0.9f
            ring(up * -1.73f, 1.5f, 0.015f, 0xFF9475)
            ring(up * -1.73f, 0.78f, 0.022f, 0xF063B6)
            val axis = V(0f, 0f, 1f)
            ring(up * 0.4f, 2.15f, 0.02f, 0xF5AF59, axis)
            repeat(60) { i ->
                val angle = i * TAU / 60
                val p = V(cos(angle), sin(angle), 0f)
                tube(p * 2.19f + up * 0.4f, p * (if (i % 5 == 0) 2.4f else 2.26f) + up * 0.4f, 0.015f, 0xFFCB74, sides = 5)
            }
        }
        val gems = listOf(3, 6, 12, 24).map { facets ->
            sculpt {
                val palette = listOf(0xBE4AE9, 0x6533C2, 0xF153AE, 0x9E5AFE, 0x5450DE, 0xAD82FF)
                polish = 0.95f
                repeat(facets) { i ->
                    val step = TAU / facets
                    val a = radial(step * i) * 1.12f
                    val b = radial(step * (i + 1)) * 1.12f
                    val c = radial(step * (i + 0.5f)) * 0.95f + up * 0.85f
                    val d = radial(step * (i - 0.5f)) * 0.95f + up * 0.85f
                    val color = palette[i % palette.size]
                    triangle(a, b, c, color)
                    triangle(a, c, d, palette[(i + 2) % palette.size])
                    triangle(d, c, up * 1.82f, 0xF8A5E7)
                    triangle(b, a, up * -1.45f, color)
                }
            }
        }

        var cut = 2
        var lift = 0.12f
        panel.scene("Amethyst", "TRIANGLES", "Space   Show satellite gems")
        panel.slider("Lift", lift, 0f, 0.6f) { lift = it }
        panel.animation()
        panel.button("Change cut") { cut = (cut + 1) % gems.size }
        panel.button("Toggle satellites") { alternate = !alternate }

        onFrame { time ->
            val t = time * 0.52f
            stage.look(0.3f, 0.23f, 9.25f, up * -0.06f)
            stage.lamp = V(-1f, 0.5f, 2.2f)
            stage.power = 2f
            stage.render {
                place(pedestal)
                place(gems[cut], pose(up * (lift + 0.12f * sin(t * 3)), t, 0.13f))
                if (!alternate) {
                    repeat(7) { i ->
                        val a = i * TAU / 7 + t
                        val p = radial(a) * 1.78f + up * (0.5f * cos(a) + 0.15f * sin(a * 3 + t))
                        place(gems[1], pose(p, -t, 0.35f * cos(a)).scaled(0.18f, 0.24f, 0.18f))
                    }
                }
            }

            panel.caption = "${12 shl cut} triangles per main gem"
        }
    }
}
