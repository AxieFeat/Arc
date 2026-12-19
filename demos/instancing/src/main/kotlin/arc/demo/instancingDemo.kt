package arc.demo

import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.util.Color
import korlibs.math.geom.Matrix4

private const val SIDE = 28
private const val COUNT = SIDE * SIDE

fun main() {
    runDemo {
        val renderer = own(ForwardRenderer(context, embedded))
        val tile = rectangle()
        val material = own(Material.unlit())
        val transforms = Array(COUNT) { i ->
            val x = ((i % SIDE + 0.5f) / SIDE - 0.5f) * 1.86f
            val y = ((i / SIDE + 0.5f) / SIDE - 0.5f) * 1.86f
            Matrix4.IDENTITY.translated(x, y, 0f).scaled(0.028f, 0.028f, 1f)
        }
        val colors = Array(COUNT) { i -> Color.of(38 + i % SIDE * 7, 75 + i / SIDE * 6, 210) }

        onFrame { time ->
            renderer.instancing = !alternate && device.capabilities.geometry.instancing
            val highlight = (time * 10).toInt() % SIDE
            renderer.render(Matrix4.IDENTITY) {
                for (i in transforms.indices) {
                    val tint = if (i % SIDE == highlight) Color.WHITE else colors[i]
                    draw(tile, material, transforms[i], tint)
                }
            }

            val draws = renderer.statistics.draws
            if (verifying) check(draws == if (renderer.instancing) 1 else COUNT)
            title("$COUNT tiles   /   $draws draws   /   Space toggles instancing")
        }
    }
}
