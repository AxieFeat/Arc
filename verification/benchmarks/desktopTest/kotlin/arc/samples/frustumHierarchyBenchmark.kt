package arc.samples

import arc.ArcObjectProvider
import arc.culling.Frustum
import arc.culling.FrustumIntersection
import arc.graphics.Camera
import korlibs.math.geom.Vector3F

private const val RADIUS = 24
private const val SECTION_COUNT = 8
private const val MEASURED_ROUNDS = 5
private const val ITERATIONS = 100

@Suppress("MagicNumber") // Fixed reference workload; these are scene dimensions, not engine constants.
fun main() {
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    val camera = Camera.of(70f, 1280f, 720f)
    camera.position = Vector3F(2f, 80f, 3f)
    camera.update()
    val frustum = camera.frustum
    val expected = baseline(frustum)
    check(hierarchical(frustum) == expected)
    val chunks = (RADIUS * 2 + 1) * (RADIUS * 2 + 1)
    val intersectingChunks = intersectingChunks(frustum)
    println("visible=$expected candidates=${chunks * SECTION_COUNT} parentTests=$chunks fallbackTests=${intersectingChunks * SECTION_COUNT}")

    repeat(150) {
        baseline(frustum)
        hierarchical(frustum)
    }
    repeat(MEASURED_ROUNDS) {
        var visible = 0
        val baselineStart = System.nanoTime()
        repeat(ITERATIONS) { visible += baseline(frustum) }
        val baselineNs = (System.nanoTime() - baselineStart) / ITERATIONS
        val optimizedStart = System.nanoTime()
        repeat(ITERATIONS) { visible += hierarchical(frustum) }
        val optimizedNs = (System.nanoTime() - optimizedStart) / ITERATIONS
        check(visible == expected * ITERATIONS * 2)
        println("baselineNs=$baselineNs hierarchicalNs=$optimizedNs")
    }
}

private fun baseline(frustum: Frustum): Int {
    var visible = 0
    for (z in -RADIUS..RADIUS) {
        for (x in -RADIUS..RADIUS) {
            visible += visibleSections(frustum, x * 16f, z * 16f)
        }
    }
    return visible
}

private fun hierarchical(frustum: Frustum): Int {
    var visible = 0
    for (z in -RADIUS..RADIUS) {
        for (x in -RADIUS..RADIUS) {
            val minX = x * 16f
            val minZ = z * 16f
            when (classifyChunk(frustum, minX, minZ)) {
                FrustumIntersection.OUTSIDE -> Unit
                FrustumIntersection.INSIDE -> visible += SECTION_COUNT
                FrustumIntersection.INTERSECTING -> visible += visibleSections(frustum, minX, minZ)
            }
        }
    }
    return visible
}

private fun intersectingChunks(frustum: Frustum): Int {
    var intersecting = 0
    for (z in -RADIUS..RADIUS) {
        for (x in -RADIUS..RADIUS) {
            if (classifyChunk(frustum, x * 16f, z * 16f) == FrustumIntersection.INTERSECTING) intersecting++
        }
    }
    return intersecting
}

private fun classifyChunk(frustum: Frustum, minX: Float, minZ: Float): FrustumIntersection =
    frustum.classifyBox(minX, 0f, minZ, minX + 16f, SECTION_COUNT * 16f, minZ + 16f)

private fun visibleSections(frustum: Frustum, minX: Float, minZ: Float): Int {
    var visible = 0
    for (section in 0 until SECTION_COUNT) {
        val minY = section * 16f
        if (frustum.isBoxInFrustum(minX, minY, minZ, minX + 16f, minY + 16f, minZ + 16f)) visible++
    }
    return visible
}
