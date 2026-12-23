package arc.samples

import arc.ArcObjectProvider
import arc.graphics.Camera
import arc.graphics.ScreenRayProjector
import arc.graphics.screenRay
import arc.graphics.screenRays
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

private const val SAMPLES = 100_000
private const val WIDTH = 1280
private const val HEIGHT = 720

@Suppress("MagicNumber") // Fixed scene and warmup parameters.
fun main() {
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    val camera = Camera.of(65f, WIDTH.toFloat(), HEIGHT.toFloat())
    camera.update()
    val projector = checkNotNull(camera.screenRays())
    val bean = ManagementFactory.getThreadMXBean() as ThreadMXBean
    check(bean.isThreadAllocatedMemorySupported)
    bean.isThreadAllocatedMemoryEnabled = true
    val thread = Thread.currentThread().threadId()

    val expected = sample(camera, null)
    check(sample(camera, projector) == expected)
    repeat(5) {
        check(sample(camera, null) == expected)
        check(sample(camera, projector) == expected)
    }
    val modes = listOf(null, projector)
    repeat(5) {
        for (cached in modes) {
            val bytes = bean.getThreadAllocatedBytes(thread)
            val start = System.nanoTime()
            val result = sample(camera, cached)
            val time = System.nanoTime() - start
            val allocated = bean.getThreadAllocatedBytes(thread) - bytes
            check(result == expected)
            println("cached=${cached != null} heapBytesPer=${allocated.toDouble() / SAMPLES} nsPer=${time.toDouble() / SAMPLES} checksum=$result")
        }
    }
}

@Suppress("MagicNumber") // A deterministic sequence spans the reference viewport.
private fun sample(camera: Camera, projector: ScreenRayProjector?): Double {
    var sum = 0.0
    repeat(SAMPLES) {
        val x = (it % WIDTH).toFloat()
        val y = ((it * 11) % HEIGHT).toFloat()
        val ray = checkNotNull(if (projector == null) camera.screenRay(x, y) else projector.rayAt(x, y))
        sum += ray.direction.z
    }
    return sum
}
