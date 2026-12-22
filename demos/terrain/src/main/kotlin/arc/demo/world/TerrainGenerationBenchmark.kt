package arc.demo.world

import arc.demo.world.chunk.Chunk
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

/** Opt-in allocation probe; only CPU chunk construction and population run inside the measurement. */
internal object TerrainGenerationBenchmark {

    private const val CHUNKS = 8
    private const val WARMUP = 5
    private const val SAMPLES = 5

    fun run(world: World) {
        val bean = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        check(bean != null && bean.isThreadAllocatedMemorySupported) { "The JVM cannot measure thread allocations" }
        val enabled = bean.isThreadAllocatedMemoryEnabled
        if (!enabled) bean.isThreadAllocatedMemoryEnabled = true
        try {
            val samples = LongArray(SAMPLES)
            var expectedCells = -1
            repeat(WARMUP + SAMPLES) { index ->
                val sample = measure(world, bean)
                if (expectedCells < 0) expectedCells = sample.cells
                check(sample.cells == expectedCells) { "The generated terrain changed between samples" }
                if (index >= WARMUP) samples[index - WARMUP] = sample.bytes
            }
            samples.sort()
            val median = samples[SAMPLES / 2]
            println("Terrain generation chunks=$CHUNKS cells=$expectedCells medianBytes=$median sortedBytes=${samples.contentToString()}")
        } finally {
            if (!enabled) bean.isThreadAllocatedMemoryEnabled = false
        }
    }

    private fun measure(world: World, bean: ThreadMXBean): Sample {
        val before = bean.currentThreadAllocatedBytes
        val chunks = Array(CHUNKS) { index ->
            Chunk(world, index - CHUNKS / 2, index % 3 - 1).also(world.generator::populate)
        }
        val bytes = bean.currentThreadAllocatedBytes - before

        // Consume the retained chunks after reading the counter; counting is not part of generation.
        var cells = 0
        for (chunk in chunks) {
            for (section in chunk.sections) {
                if (section != null) cells += section.blocks.count { it != null }
            }
        }
        return Sample(cells, bytes)
    }

    private data class Sample(val cells: Int, val bytes: Long)
}
