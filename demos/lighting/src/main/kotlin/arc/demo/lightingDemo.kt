package arc.demo

import arc.lighting.Directional
import arc.lighting.ForwardMaterial
import arc.lighting.Point
import arc.lighting.lighting
import arc.lighting.pbr
import arc.renderer.Material
import arc.util.Color
import kotlin.math.cos
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

private const val BRASS = 0xDFA356
private const val ENAMEL = 0x193955

fun main() {
    runDemo {
        val stage = Stage(this)
        stage.skyTop = 0x060B23
        stage.horizon = 0x225673
        stage.stars = 1f
        val pass = own(ForwardMaterial(context, embedded))
        val planet = sphere()
        val instrument = observatory()
        val sphere = sculpt {
            glow = 1f
            ball(origin, 0.29f, 0xFFD676, 36)
            ring(origin, 0.35f, 0.013f, 0xFF9E31, V(0f, 0f, 1f))
        }
        val orbit = sculpt {
            polish = 0.88f
            ring(origin, 1.94f, 0.047f, BRASS, V(0f, 0f, 1f))
            repeat(36) { i ->
                val a = i * TAU / 36
                ball(V(cos(a), sin(a), 0f) * 1.94f, if (i % 3 == 0) 0.065f else 0.033f, 0xFFF2C4, 8)
            }
        }
        val palette = listOf(0x49CADD, 0xED6E46, 0xFFB63D, 0xE2EFF8, 0x9E7CDE)
        val surfaces = palette.mapIndexed { i, value ->
            Material.pbr {
                color = Color.of(value shr 16, value shr 8 and 255, value and 255)
                roughness = 0.25f + i * 0.1f
                metallic = if (i == 2) 0.75f else 0.12f
            }
        }
        val lights = lighting {
            add(Directional(stage.sun * -1f, Color.WHITE, 2.8f))
            add(Directional(V(-0.5f, 0.3f, 1f), Color.of(82, 167, 255), 3.3f))
        }
        val lamp = Point(origin, 5f, Color.of(255, 193, 87), 8f)
        val slot = lights.add(lamp)
        var power = 8f
        var tilt = 0.35f
        panel.scene("Helios", "PBR LIGHTING", "Space   Toggle point light")
        panel.slider("Lamp power", power, 0f, 18f) { power = it }
        panel.slider("Orbit tilt", tilt, -0.75f, 0.75f) { tilt = it }
        panel.animation()
        panel.button("Switch lamp") { alternate = !alternate }

        onFrame { time ->
            val t = time * 0.58f
            val point = radial(t - 2.45f) * 1.5f + up * (0.65f * sin(t))
            stage.look(0.35f + 0.15f * sin(t), 0.32f, 8.65f, up * -0.48f)
            stage.lamp = point
            stage.power = if (alternate) 0f else power * 0.28f
            stage.render {
                place(instrument)
                place(orbit, pose(yaw = t * 0.5f))
                place(orbit, pose(yaw = t * 0.5f + 1.57f))
                if (!alternate) place(sphere, pose(point), false)
            }

            lights[slot] = lamp.copy(position = point, intensity = if (alternate) 0f else power)
            pass.render(lights, stage.camera, stage.eye) {
                draw(planet, surfaces[0], pose().scaled(1.76f, 1.76f, 1.76f))
                for (i in 1..4) {
                    val size = 0.92f - 0.075f * i
                    val p = radial(i * TAU / 4 + t * 0.58f) * 1.39f
                    draw(planet, surfaces[i], pose(p + up * (p.x * tilt)).scaled(size, size, size))
                }
            }

            panel.caption = if (alternate) "Directional lights only" else "2 suns   /   1 moving point"
        }
    }
}

private fun Demo.observatory() = sculpt {
    polish = 0.72f
    pillar(-2.44f, 0.36f, 1.96f, ENAMEL, 1.75f)
    pillar(-2.09f, 0.08f, 1.8f, BRASS)
    pillar(-2.01f, 0.17f, 1.69f, ENAMEL, 1.44f)
    pillar(-1.85f, 0.42f, 0.75f, BRASS, 0.12f)
    pillar(-1.43f, 0.65f, 0.1f, BRASS)
    ring(up * -2.37f, 1.94f, 0.038f, BRASS)
    ring(up * -1.84f, 1.33f, 0.021f, BRASS)
    ring(origin, 2.12f, 0.056f, 0xE8BC81)
    ring(origin, 2.24f, 0.017f, BRASS)
    repeat(72) { i ->
        val p = radial(i * TAU / 72)
        tube(p * 2.07f, p * (if (i % 6 == 0) 2.3f else 2.19f), 0.017f, BRASS, sides = 6)
        tube(p * 1.9f - up * 2.37f, p * 1.78f - up * 2.12f, 0.018f, BRASS, sides = 6)
    }
}
