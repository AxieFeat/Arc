package arc.asset

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

private const val ASSET_BYTES = 65_536
private const val CREATES = 300
private const val HASHES = 10_000
private const val ROUNDS = 7

@Volatile
private var sink: RuntimeAsset? = null

@Volatile
private var checksum = 0

@Suppress("MagicNumber") // Deterministic binary data and fixed warmup rounds.
fun main() {
    val bean = ManagementFactory.getThreadMXBean() as ThreadMXBean
    check(bean.isThreadAllocatedMemorySupported)
    bean.isThreadAllocatedMemoryEnabled = true
    val data = ByteArray(ASSET_BYTES) { (it * 163 + 71).toByte() }
    val expected = data.contentHashCode()
    val create = { sink = SimpleRuntimeAsset.Factory.create(data) }
    repeat(4) { measure(bean, CREATES, create) }
    val creates = List(ROUNDS) { measure(bean, CREATES, create) }
    val asset = checkNotNull(sink)
    val hash = { checksum = asset.hashCode() }
    repeat(3) { measure(bean, HASHES, hash) }
    val hashes = List(ROUNDS) { measure(bean, HASHES, hash) }
    check(asset.bytes.contentHashCode() == expected && checksum == expected)
    report("create", creates)
    report("hash", hashes)
    println("checksum=$checksum")
}

private fun measure(bean: ThreadMXBean, count: Int, block: () -> Unit): Pair<Long, Long> {
    val thread = Thread.currentThread().threadId()
    val before = bean.getThreadAllocatedBytes(thread)
    val start = System.nanoTime()
    repeat(count) { block() }
    val elapsed = System.nanoTime() - start
    return elapsed / count to (bean.getThreadAllocatedBytes(thread) - before) / count
}

private fun report(label: String, measurements: List<Pair<Long, Long>>) {
    val middle = measurements.size / 2
    val time = measurements.map { it.first }.sorted()[middle]
    val bytes = measurements.map { it.second }.sorted()[middle]
    println("$label ns/op=$time B/op=$bytes")
}
