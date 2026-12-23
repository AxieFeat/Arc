package arc.samples

/**
 * Exclude warmup, presentation and readback. Collect GPU intervals as frame slots retire.
 * A full query FIFO never skips the draw or blocks the CPU. Report pending/untimed counts
 * alongside the available GPU sample count; omit GPU percentiles when no result was ready.
 *
 * @param name Label of the benchmark.
 * @param draw Work to record during each measured frame.
 *
 * @return Total frame count including warmup and repeated measurements.
 */
@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.profileFrames(name: String, draw: () -> Unit): Int {
    val benchmark = java.lang.Boolean.getBoolean("arc.sample.benchmark")
    val warmup = if (benchmark) 120 else 3
    val count = if (benchmark) 600 else 12
    val repeats = if (benchmark) 3 else 1
    repeat(repeats) { run ->
        val cpu = RecordingCost(count)
        val timings = if (device.capabilities.timestamps) GpuFrameTimings(device.createGpuTimer(16), count) else null
        timings.use { gpu ->
            repeat(warmup + count + 4) { step ->
                val measured = step in warmup until warmup + count
                context.beginFrame()
                try {
                    gpu?.collect()
                    if (measured) {
                        val recording = gpu?.takeIf { it.begin() }
                        cpu.measure(draw)
                        recording?.end()
                    } else if (step < warmup) {
                        draw()
                    }
                } finally {
                    context.endFrame()
                }
            }
            gpu?.collect()
            check(cpu.times.size == count)
            val prefix = "$name.$run"
            cpu.bytesPerFrame?.let { report["$prefix.cpu.allocatedBytesPerFrame"] = it.toString() }
            if (gpu != null) {
                report["$prefix.gpu.samples"] = gpu.times.size.toString()
                report["$prefix.gpu.pending"] = (gpu.submitted - gpu.times.size).toString()
                report["$prefix.gpu.untimed"] = (count - gpu.submitted).toString()
            }
            for (p in listOf(50, 95, 99)) {
                report["$prefix.cpu.p$p.ns"] = cpu.times.percentile(p).toString()
                if (gpu != null && gpu.times.size != 0) report["$prefix.gpu.p$p.ns"] = gpu.times.percentile(p).toString()
            }
        }
    }
    return repeats * (warmup + count)
}

internal fun GeometrySample.measureGraph(name: String, draw: () -> Unit) {
    if (java.lang.Boolean.getBoolean("arc.sample.benchmark")) profileFrames(name, draw)
}
