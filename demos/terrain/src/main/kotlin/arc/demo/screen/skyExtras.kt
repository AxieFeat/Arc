package arc.demo.screen

import arc.demo.shader.VertexFormatContainer
import arc.graphics.DrawerMode
import arc.util.Color
import korlibs.math.geom.Vector3F
import java.lang.Math
import java.util.Random
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

import arc.graphics.Drawer
import arc.graphics.vertex.VertexBuffer

// Stars from minecraft 1.8
internal fun Drawer.buildStars(): VertexBuffer = begin(DrawerMode.TRIANGLES, VertexFormatContainer.positionColor, 19000).use { buffer ->
    val random = Random(10842L)

    repeat(1499) {
        var d0 = (random.nextFloat() * 2.0f - 1.0f).toDouble()
        var d1 = (random.nextFloat() * 2.0f - 1.0f).toDouble()
        var d2 = (random.nextFloat() * 2.0f - 1.0f).toDouble()
        val d3 = (0.15f + random.nextFloat() * 0.1f).toDouble()
        var d4 = d0 * d0 + d1 * d1 + d2 * d2

        if (d4 < 1.0 && d4 > 0.01) {
            d4 = 1.0 / sqrt(d4)
            d0 *= d4
            d1 *= d4
            d2 *= d4

            val d5 = d0 * 100.0
            val d6 = d1 * 100.0
            val d7 = d2 * 100.0
            val d8 = atan2(d0, d2)
            val d9 = sin(d8)
            val d10 = cos(d8)
            val d11 = atan2(sqrt(d0 * d0 + d2 * d2), d1)
            val d12 = sin(d11)
            val d13 = cos(d11)
            val d14 = random.nextDouble() * Math.PI * 2.0
            val d15 = sin(d14)
            val d16 = cos(d14)

            val vertices = Array(4) { Vector3F(0f, 0f, 0f) }

            for (j in 0..3) {
                val d18 = ((j and 2) - 1).toDouble() * d3
                val d19 = ((j + 1 and 2) - 1).toDouble() * d3
                val d21 = d18 * d16 - d19 * d15
                val d22 = d19 * d16 + d18 * d15
                val d23 = d21 * d12
                val d24 = -d21 * d13
                val d25 = d24 * d9 - d22 * d10
                val d26 = d22 * d9 + d24 * d10

                vertices[j] = Vector3F(
                    (d5 + d25).toFloat(),
                    (d6 + d23).toFloat(),
                    (d7 + d26).toFloat()
                )
            }

            buffer.addVertex(vertices[0].x, vertices[0].y, vertices[0].z).setColor(Color.WHITE)
            buffer.addVertex(vertices[1].x, vertices[1].y, vertices[1].z).setColor(Color.WHITE)
            buffer.addVertex(vertices[2].x, vertices[2].y, vertices[2].z).setColor(Color.WHITE)

            buffer.addVertex(vertices[0].x, vertices[0].y, vertices[0].z).setColor(Color.WHITE)
            buffer.addVertex(vertices[2].x, vertices[2].y, vertices[2].z).setColor(Color.WHITE)
            buffer.addVertex(vertices[3].x, vertices[3].y, vertices[3].z).setColor(Color.WHITE)
        }
    }

    buffer.build()
}
