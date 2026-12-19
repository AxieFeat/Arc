package arc.demo

import arc.lighting.Directional
import arc.lighting.ForwardMaterial
import arc.lighting.Point
import arc.lighting.lighting
import arc.lighting.pbr
import arc.renderer.Material
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import kotlin.math.cos
import kotlin.math.sin

fun main() {
    runDemo {
        val pass = own(ForwardMaterial(context, embedded))
        val mesh = sphere()
        val surfaces = List(5) { index ->
            Material.pbr {
                color = Color.of(235, 155, 64)
                roughness = 0.1f + index * 0.2f
                metallic = 1f
            }
        }
        val ceramic = Material.pbr {
            color = Color.of(61, 164, 234)
            roughness = 0.48f
        }
        val eye = Vector3F(0f, 0f, -2f)
        val lights = lighting {
            add(Directional(Vector3F(0f, 0f, 1f), Color.WHITE, 1.3f))
        }
        val lamp = Point(Vector3F(0f, 0f, -1f), 3f, Color.WHITE, 1.7f)
        val slot = lights.add(lamp)

        onFrame { time ->
            val horizontal = if (verifying) 0f else x
            val vertical = if (verifying) 0f else y
            val position = Vector3F(horizontal + cos(time) * 0.45f, vertical + sin(time) * 0.35f, -0.9f)
            lights[slot] = lamp.copy(position = position, intensity = if (alternate) 0f else lamp.intensity)
            pass.render(lights, Matrix4.IDENTITY, eye) {
                for (column in surfaces.indices) {
                    val offset = (column - 2) * 0.38f
                    draw(mesh, surfaces[column], Matrix4.IDENTITY.translated(offset, 0.32f, 0f).scaled(0.34f, 0.56f, 0.34f))
                    draw(mesh, ceramic, Matrix4.IDENTITY.translated(offset, -0.32f, 0f).scaled(0.34f, 0.56f, 0.34f))
                }
            }

            val mode = if (alternate) "sun" else "sun + moving point"
            title("$mode   /   Space toggles point light   /   ${pass.lights.uploadedBytes} B uploaded")
        }
    }
}
