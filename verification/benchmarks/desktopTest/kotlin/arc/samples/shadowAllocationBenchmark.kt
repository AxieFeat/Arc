package arc.samples

import arc.ArcRuntime
import arc.gl.OpenGL
import arc.graphics.RenderContext
import arc.lighting.ShadowBudget
import arc.lighting.ShadowMaps
import arc.renderer.Fullscreen
import arc.window.defaultWindowDriver
import com.sun.management.ThreadMXBean
import korlibs.math.geom.Matrix4
import java.lang.management.ManagementFactory

private const val WARMUP_ROUNDS = 12
private const val MEASURED_ROUNDS = 3
private const val FRAMES_PER_ROUND = 128
private const val VIEW_SIZE = 16

/**
 * Measure Java heap bytes allocated on the render thread, not GPU memory or frame time. Each frame
 * updates 11 empty, 16-pixel shadow maps, looks up their depth views and draws the shadow resolve.
 * Use the same JDK and driver for both revisions; the first twelve rounds are not reported.
 */
fun main() {
    val allocations = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
    check(allocations.isThreadAllocatedMemorySupported) { "Thread allocation accounting is unavailable" }
    allocations.isThreadAllocatedMemoryEnabled = true

    val application = createApplication {
        ArcRuntime.configure {
            window(defaultWindowDriver("sdl"))
            graphics(OpenGL)
        }
    }
    application.init()
    try {
        application.window.isHidden = true
        application.window.isVsync = false
        val context = application.renderContext
        val budget = ShadowBudget(VIEW_SIZE, cascades = 4, point = true, spot = true)
        require(context.capabilities.maxTextureUnits >= budget.maps) { "The benchmark requires ${budget.maps} texture units" }
        ShadowMaps(context, budget).use { shadows ->
            Fullscreen(context).use { screen ->
                val probe = ShadowAllocationProbe(context, shadows, screen, allocations)
                repeat(WARMUP_ROUNDS + MEASURED_ROUNDS, probe::runRound)
            }
        }
    } finally {
        application.close()
    }
}

private class ShadowAllocationProbe(
    private val context: RenderContext,
    private val shadows: ShadowMaps,
    private val screen: Fullscreen,
    private val allocations: ThreadMXBean,
) {

    private val projections = List(shadows.config.maps) { Matrix4.IDENTITY }

    fun runRound(round: Int) {
        var update = 0L
        var lookup = 0L
        var project = 0L
        var checksum = 0
        repeat(FRAMES_PER_ROUND) {
            context.beginFrame()
            try {
                context.setViewport(0, 0, VIEW_SIZE, VIEW_SIZE)
                update += allocated { shadows.update(projections, emptyList()) }
                lookup += allocated {
                    for (index in projections.indices) {
                        checksum += System.identityHashCode(shadows.depth(index))
                    }
                }
                project += allocated { shadows.project(screen, Matrix4.IDENTITY) }
            } finally {
                context.endFrame()
            }
        }
        if (round >= WARMUP_ROUNDS) {
            println("round=${round - WARMUP_ROUNDS + 1} bytes/update=${update / FRAMES_PER_ROUND} " +
                    "bytes/all-depth-views=${lookup / FRAMES_PER_ROUND} bytes/resolve=${project / FRAMES_PER_ROUND} check=$checksum")
        }
    }

    private inline fun allocated(block: () -> Unit): Long {
        val before = allocations.currentThreadAllocatedBytes
        block()
        return allocations.currentThreadAllocatedBytes - before
    }
}
