package arc.demo

import kotlin.math.cos
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

private const val STONE = 0xFFD59C
private const val PLASTER = 0xFAEACC
private const val CLAY = 0xC9603A
private const val CASCADES = 4

fun main() {
    runDemo {
        val stage = Stage(this, CASCADES)
        stage.skyTop = 0x589AC7
        stage.horizon = 0xFFD799
        stage.radius = 6.4f
        val court = courtyard()
        val pavilion = sculpt {
            for (i in -1..1) {
                arch(i * 1.72f, -0.65f)
            }
            block(0f, 2.67f, -0.65f, 5.36f, 0.13f, 0.72f, CLAY)
            block(0f, 2.78f, -0.65f, 5.48f, 0.1f, 0.83f, STONE)
            repeat(17) { i ->
                block(i * 0.32f - 2.56f, 2.89f, 0.07f, 0.15f, 0.17f, 2.95f, 0x984830)
            }
            repeat(2) { i ->
                val x = if (i == 0) 2.55f else -2.55f
                block(x, 1.4f, 1.16f, 0.19f, 2.8f, 0.19f, CLAY)
            }
            block(0f, 2.69f, 1.16f, 5.4f, 0.22f, 0.18f, 0xAE5635)
        }

        var elevation = 0.73f
        var heading = 0.8f
        var sunTime = 0f
        panel.scene("The loggia", "SHADOW MAPS", "Space   Freeze daylight")
        panel.slider("Sun elevation", elevation, 0.24f, 1.4f) { elevation = it }
        panel.slider("Sun direction", heading, 0f, TAU) { heading = it }
        panel.slider("PCF radius", 1f, 0f, 2f) { stage.softness = it }
        panel.animation()
        panel.button("Freeze / resume") { alternate = !alternate }

        onFrame { time ->
            if (!alternate) sunTime = time
            stage.sun = orbit(heading + sunTime * 0.28f, elevation)
            stage.look(0.55f, 0.48f, 13.5f, up * 0.5f)
            stage.render(0L) {
                place(court)
                place(pavilion)
            }

            if (verifying) check(stage.updates == if (frame == 2 || frame == 3) 0 else CASCADES)
            panel.caption = "${stage.updates} / $CASCADES cascades updated"
        }
    }
}

private fun Demo.courtyard() = sculpt {
    block(0f, -0.52f, 0f, 7.8f, 0.22f, 6.5f, CLAY)
    block(0f, -0.33f, 0f, 7.65f, 0.2f, 6.35f, STONE)
    block(0f, -0.13f, -0.73f, 7.5f, 0.26f, 4.7f, PLASTER)
    polish = 0.82f
    block(0f, -0.18f, 2.25f, 6.95f, 0.08f, 1.45f, 0x209FAD)
    polish = 0.1f
    for (i in -9..9) {
        block(0.38f * i, -0.1f, 2.96f, 0.37f, 0.26f, 0.23f, PLASTER)
    }
    for (side in listOf(-1f, 1f)) {
        block(side * 3.55f, -0.1f, 2.3f, 0.4f, 0.26f, 1.54f, PLASTER)
        repeat(4) { i ->
            val base = V(side * (3.12f + sin(i * 2f) * 0.17f), 0f, 1.04f - i * 1.08f)
            val h = 2.28f + sin(i * 4f + side) * 0.71f
            tube(base, base + up * 0.8f, 0.09f, 0x85482A)
            ball(base + up * (h * 0.55f + 0.3f), 0.38f, 0x206456, 12, V(1f, h * 1.56f, 1f))
            tube(base, base + up * 0.35f, 0.26f, CLAY, 0.34f)
        }
    }
    for (i in -2..2) {
        val p = V(i * 1.05f, -0.12f, 2.25f)
        tube(p, p + up * 0.1f, 0.35f, 0x167965, sides = 10)
        ball(p + up * 0.14f, 0.13f, 0xFF9372, 10)
    }
}

private fun Sculpture.arch(x: Float, z: Float) {
    for (i in listOf(-1f, 1f)) {
        val p = x + i * 0.74f
        block(p, 0.8f, z, 0.24f, 1.6f, 0.48f, PLASTER)
        block(p, 0.14f, z, 0.34f, 0.28f, 0.62f, STONE)
        block(p, 1.56f, z, 0.34f, 0.14f, 0.62f, CLAY)
    }
    repeat(18) { i ->
        val a = i * TAU / 36
        val b = (i + 1) * TAU / 36
        val p = V(x + 0.62f * cos(a), 1.6f + 0.8f * sin(a), z)
        val q = V(x + 0.62f * cos(b), 1.6f + 0.8f * sin(b), z)
        val dz = V(0f, 0f, 0.24f)
        val c = V(p.x, 2.64f, z)
        val d = V(q.x, 2.64f, z)
        quad(p + dz, c + dz, d + dz, q + dz, PLASTER)
        quad(q - dz, d - dz, c - dz, p - dz, PLASTER)
        quad(p + dz, q + dz, q - dz, p - dz, STONE)
        tube(p + dz, q + dz, 0.046f, CLAY, sides = 8)
    }
    block(x - 0.74f, 2.12f, z, 0.24f, 1.04f, 0.48f, PLASTER)
    block(x + 0.74f, 2.12f, z, 0.24f, 1.04f, 0.48f, PLASTER)
}
