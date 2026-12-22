package arc.demo

import arc.graphics.vertex.Mesh
import kotlin.math.cos
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

const val TAU = 6.2831855f
val up = V(0f, 1f, 0f)
val origin = V(0f, 0f, 0f)
private val corners = intArrayOf(0, 1, 2, 2, 3, 0)

fun Demo.sculpt(body: Sculpture.() -> Unit): Mesh = Sculpture().apply(body).build(this)

fun cross(a: V, b: V) = V(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)

fun radial(angle: Float) = V(cos(angle), 0f, -sin(angle))

fun Sculpture.ball(p: V, radius: Float, color: Int, steps: Int = 24, scale: V = V(1f, 1f, 1f)) {
    val rings = steps / 2
    repeat(steps) { i ->
        repeat(rings) { j ->
            for (corner in corners) {
                val a = (i + if (corner == 1 || corner == 2) 1 else 0) * TAU / steps
                val b = ((j + if (corner >= 2) 1 else 0).toFloat() / rings - 0.5f) * TAU * 0.5f
                val n = radial(a) * cos(b) + up * sin(b)
                val point = V(n.x * scale.x, n.y * scale.y, n.z * scale.z)
                val normal = V(n.x / scale.x, n.y / scale.y, n.z / scale.z).normalized()
                vertex(p + point * radius, normal, color)
            }
        }
    }
}

fun Sculpture.pillar(y: Float, height: Float, radius: Float, color: Int, top: Float = radius, sides: Int = 64) {
    tube(up * y, up * (y + height), radius, color, top, sides)
}

fun Sculpture.tube(a: V, b: V, radius: Float, color: Int, top: Float = radius, sides: Int = 16) {
    val axis = (b - a).normalized()
    val r = cross(axis, if (kotlin.math.abs(axis.y) > 0.95f) V(0f, 0f, 1f) else up).normalized()
    val s = cross(axis, r)
    repeat(sides) { i ->
        val angle = i * TAU / sides
        val next = (i + 1) * TAU / sides
        val u = r * cos(angle) + s * sin(angle)
        val v = r * cos(next) + s * sin(next)
        val p = a + u * radius
        val q = a + v * radius
        val t = b + v * top
        val w = b + u * top

        triangle(a, q, p, color)
        if (top > 0f) triangle(b, w, t, color)
        if (sides < 14 || top == 0f) {
            triangle(p, q, t, color)
            if (top > 0f) triangle(t, w, p, color)
        } else {
            val m = cross(cross(axis, u), w - p).normalized()
            val n = cross(cross(axis, v), t - q).normalized()
            vertex(p, m, color)
            vertex(q, n, color)
            vertex(t, n, color)
            vertex(t, n, color)
            vertex(w, m, color)
            vertex(p, m, color)
        }
    }
}

fun Sculpture.ring(
    center: V,
    radius: Float,
    width: Float,
    color: Int,
    axis: V = up,
    steps: Int = 72,
    start: Float = 0f,
    sweep: Float = TAU
) {
    val r = cross(axis, if (kotlin.math.abs(axis.x) < 0.95f) V(1f, 0f, 0f) else up).normalized()
    val s = cross(axis, r)
    repeat(steps) { i ->
        repeat(8) { j ->
            for (corner in corners) {
                val a = start + (i + if (corner == 1 || corner == 2) 1 else 0) * sweep / steps
                val b = (j + if (corner >= 2) 1 else 0) * TAU / 8
                val dir = r * cos(a) + s * sin(a)
                val n = dir * cos(b) + axis * sin(b)
                vertex(center + dir * radius + n * width, n, color)
            }
        }
    }
}
