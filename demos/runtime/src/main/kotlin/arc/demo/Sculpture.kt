package arc.demo

import arc.graphics.DrawerMode
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import korlibs.math.geom.Vector3F as V

/**
 * Builds immutable triangle meshes at scene load. The two UV components carry finish and emission.
 */
class Sculpture {

    private var data = FloatArray(4096)
    private var size = 0

    var polish = 0.18f
    var glow = 0f

    fun vertex(point: V, normal: V, color: Int) {
        if (size + STRIDE > data.size) data = data.copyOf(data.size * 2)
        data[size++] = point.x
        data[size++] = point.y
        data[size++] = point.z
        data[size++] = normal.x
        data[size++] = normal.y
        data[size++] = normal.z
        data[size++] = Float.fromBits(color)
        data[size++] = polish
        data[size++] = glow
    }

    fun triangle(a: V, b: V, c: V, color: Int) {
        val n = cross(b - a, c - a).normalized()
        vertex(a, n, color)
        vertex(b, n, color)
        vertex(c, n, color)
    }

    fun quad(a: V, b: V, c: V, d: V, color: Int) {
        triangle(a, b, c, color)
        triangle(c, d, a, color)
    }

    fun block(x: Float, y: Float, z: Float, width: Float, height: Float, depth: Float, color: Int) {
        val center = V(x, y, z)
        val axes = arrayOf(V(width / 2, 0f, 0f), V(0f, height / 2, 0f), V(0f, 0f, depth / 2))
        repeat(6) { face ->
            val sign = if (face < 3) 1f else -1f
            val p = center + axes[face % 3] * sign
            val u = axes[(face + 1) % 3] * sign
            val v = axes[(face + 2) % 3]
            quad(p - u - v, p + u - v, p + u + v, p - u + v, color)
        }
    }

    internal fun build(demo: Demo): Mesh {
        val words = size / STRIDE * format.nextOffset / Float.SIZE_BYTES
        val buffer = demo.context.drawer.begin(DrawerMode.TRIANGLES, format, words).use { vertices ->
            for (i in 0 until size step STRIDE) {
                val rgb = data[i + 6].toRawBits()
                vertices.addVertex(data[i], data[i + 1], data[i + 2])
                    .setTexture(data[i + 7], data[i + 8])
                    .setColor(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255, 255)
                    .setNormal(data[i + 3], data[i + 4], data[i + 5])
            }

            vertices.buildArray()
        }

        return Mesh(demo.own(buffer))
    }

    companion object {

        private const val STRIDE = 9
        private val format = VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.UV)
            .add(VertexFormatElement.COLOR)
            .add(VertexFormatElement.NORMAL)
            .add(VertexFormatElement.PADDING)
            .build()
    }
}
