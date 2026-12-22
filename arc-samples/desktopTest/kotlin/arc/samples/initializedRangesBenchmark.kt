package arc.samples

import arc.graphics.AbstractGraphicsBuffer
import arc.graphics.AbstractGraphicsDevice
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import com.ditchoom.buffer.PlatformBuffer
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

private const val CONTIGUOUS_WRITES = 250_000
private const val SPARSE_SPANS = 4_096
private const val QUERIES = 120_000
private const val PERMUTATION_STEP = 37

/**
 * CPU-only benchmark of the bookkeeping shared by graphics backends. Does not upload to a GPU.
 * Run on either revision with the same JVM and heap; use warmed rounds, not the first iteration.
 */
fun main() {
    val allocations = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
    check(allocations.isThreadAllocatedMemorySupported) { "Thread allocation accounting is unavailable" }
    allocations.isThreadAllocatedMemoryEnabled = true
    val fixture = RangeFixture()
    repeat(4) { round ->
        fixture.measure(allocations, round)
    }
}

private class RangeFixture : GeometryFixture() {

    fun measure(allocations: ThreadMXBean, round: Int) {
        Storage(device).use { storage ->
            val thread = Thread.currentThread().threadId()
            val before = allocations.getThreadAllocatedBytes(thread)
            repeat(CONTIGUOUS_WRITES) { index -> storage.markByte(index.toLong()) }
            val bytes = allocations.getThreadAllocatedBytes(thread) - before
            storage.requireInitialized(0, CONTIGUOUS_WRITES.toLong())
            println("round=$round allocated-bytes-per-contiguous-mark=${bytes.toDouble() / CONTIGUOUS_WRITES}")
        }
        Storage(device).use { storage ->
            repeat(SPARSE_SPANS) { index -> storage.markByte(index * 2L) }
            val started = System.nanoTime()
            repeat(QUERIES) { index ->
                val span = (index * PERMUTATION_STEP) % SPARSE_SPANS
                storage.requireInitialized(span * 2L, 1)
            }
            println("round=$round ns-per-sparse-query=${(System.nanoTime() - started).toDouble() / QUERIES}")
        }
    }

    private class Storage(device: AbstractGraphicsDevice) : AbstractGraphicsBuffer(
        device, BufferDescription(CONTIGUOUS_WRITES.toLong(), setOf(BufferUsage.VERTEX))
    ) {

        override val isReady = true

        fun markByte(offset: Long) {
            mark(offset, 1)
        }

        override fun upload(data: PlatformBuffer, offset: Int, bytes: Int) = error("Unexpected upload")
        override fun transfer(destination: AbstractGraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) =
            error("Unexpected copy")
        override fun download(offset: Int, bytes: Int) = error("Unexpected download")
        override fun destroy() = Unit
    }
}
