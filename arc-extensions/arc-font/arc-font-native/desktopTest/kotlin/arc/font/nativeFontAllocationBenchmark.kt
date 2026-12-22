package arc.font

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path

private const val REPEATS = 2_000
private const val ROUNDS = 4
private const val RUN_REPETITIONS = 8
private const val FONT_SIZE = 24f

/**
 * JVM allocation benchmark of shaping the same multilingual runs with the actual native provider.
 * Run one fresh JVM per revision; compare the warmed rounds, not the first round.
 */
fun main(args: Array<String>) {
    require(args.size == 1) { "Pass a TrueType/OpenType font file with Latin and Arabic coverage" }
    val data = Files.readAllBytes(Path.of(args.single()))
    val allocations = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
    check(allocations.isThreadAllocatedMemorySupported)
    allocations.isThreadAllocatedMemoryEnabled = true
    val latin = "office A\u0301 \uD83D\uDE00 ".repeat(RUN_REPETITIONS)
    val arabic = "السَّلَامُ عليكم ".repeat(RUN_REPETITIONS)
    NativeFontProvider.of().use { provider ->
        val face = provider.load("benchmark", data)
        repeat(ROUNDS) { round ->
            val thread = Thread.currentThread().threadId()
            val before = allocations.getThreadAllocatedBytes(thread)
            var glyphs = 0L
            val start = System.nanoTime()
            repeat(REPEATS) {
                glyphs += face.shape(latin, FONT_SIZE).glyphs.size
                glyphs += face.shape(arabic, FONT_SIZE, FontDirection.RTL, "ar").glyphs.size
            }
            val elapsed = System.nanoTime() - start
            val bytes = allocations.getThreadAllocatedBytes(thread) - before
            val shapes = 2 * REPEATS
            println("round=$round glyphs=$glyphs heap-bytes-per-shape=${bytes.toDouble() / shapes} ns-per-shape=${elapsed.toDouble() / shapes}")
        }
    }
}
