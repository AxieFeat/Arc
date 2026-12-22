package arc.demo

import korlibs.math.geom.Matrix4
import kotlin.math.cos
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

fun rgb(color: Int) = V((color shr 16 and 255) / 255f, (color shr 8 and 255) / 255f, (color and 255) / 255f)

fun orbit(yaw: Float, pitch: Float) = V(sin(yaw) * cos(pitch), sin(pitch), cos(yaw) * cos(pitch))

fun pose(p: V = origin, yaw: Float = 0f, roll: Float = 0f): Matrix4 {
    val c = cos(yaw)
    val s = sin(yaw)
    val u = cos(roll)
    val v = sin(roll)

    return Matrix4.fromRows(
        c * u, -c * v, s, p.x,
        v, u, 0f, p.y,
        -s * u, s * v, c, p.z,
        0f, 0f, 0f, 1f
    )
}

private fun dot(a: V, b: V) = a.x * b.x + a.y * b.y + a.z * b.z

internal fun view(eye: V, front: V): Matrix4 {
    val right = cross(up, front).normalized()
    val vertical = cross(front, right)
    return Matrix4.fromRows(
        right.x, right.y, right.z, -dot(right, eye),
        vertical.x, vertical.y, vertical.z, -dot(vertical, eye),
        front.x, front.y, front.z, -dot(front, eye),
        0f, 0f, 0f, 1f
    )
}

internal fun perspective(aspect: Float, offset: Float) = Matrix4.fromRows(
    2.6f / aspect, 0f, -offset, 0f,
    0f, 2.6f, 0f, 0f,
    0f, 0f, -1.002f, -0.2002f,
    0f, 0f, -1f, 0f
)
