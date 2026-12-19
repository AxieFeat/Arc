package arc.demo

import arc.lighting.ShadowBudget
import arc.lighting.ShadowCaster
import arc.lighting.ShadowMaps
import arc.renderer.Fullscreen
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import kotlin.math.sin

private const val RESOLUTION = 256
private const val CASCADES = 4

fun main() {
    runDemo {
        val budget = ShadowBudget(RESOLUTION, CASCADES, point = false, spot = false)
        val maps = own(ShadowMaps(context, budget, embedded))
        val screen = own(Fullscreen(context, embedded))
        val mesh = cube()
        val view = Matrix4.fromRows(
            1f, 0f, 0.7f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )
        val projections = List(CASCADES) { i ->
            ShadowMaps.cascade(view, Vector3F(0f, 0f, 0f), 0.25f * (1 shl i), RESOLUTION)
        }
        val floor = Matrix4.IDENTITY.translated(0f, 0f, 0.5f)
        val fixed = ShadowCaster(mesh, Matrix4.IDENTITY.translated(-0.3f, 0f, 0f).scaled(0.4f, 1f, 0.25f))

        onFrame { time ->
            val y = if (alternate) 0f else 0.55f * sin(time)
            val moving = ShadowCaster(mesh, Matrix4.IDENTITY.translated(0.42f, y, 0f).scaled(0.45f, 0.4f, 0.3f))
            maps.update(projections, listOf(fixed, moving), { if (alternate) -1L else frame.toLong() })
            if (verifying) check(maps.updates == if (frame == 3) 0 else CASCADES)
            maps.project(screen, floor)
            title("Cascades updated: ${maps.updates}/$CASCADES   /   Space freezes the caster and reuses the maps")
        }
    }
}
