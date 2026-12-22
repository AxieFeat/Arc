package arc.model

import arc.model.animation.AnimationClip
import arc.model.animation.ModelPose
import arc.model.animation.SimpleAnimation
import arc.model.animation.SimpleAnimator
import arc.model.animation.SimpleKeyframe
import korlibs.math.geom.Vector3F
import java.lang.management.ManagementFactory

private const val KEY_COUNT = 4_096
private const val SAMPLES = 32_768
private const val STRIDE = 1_103
private const val PROBE_ROUNDS = 6

/** Desktop CPU probe for random-access sampling against a straightforward sorted linear scan of the same keys. */
fun main() {
    val frames = List(KEY_COUNT) { index -> SimpleKeyframe(time = index.toFloat(), dataPoints = Vector3F(index.toFloat(), 0f, 0f)) }
    val clip = AnimationClip(SimpleAnimation(animators = listOf(SimpleAnimator("part", frames.toSet()))))
    val times = FloatArray(SAMPLES) { ((it * STRIDE) and (KEY_COUNT - 1)) + 0.25f }
    val clock = ManagementFactory.getThreadMXBean()
    check(clock.isCurrentThreadCpuTimeSupported) { "Thread CPU timing is unavailable" }
    clock.isThreadCpuTimeEnabled = true
    repeat(PROBE_ROUNDS) { round ->
        fun measure(label: String, sample: (Float) -> ModelPose): Double {
            var sum = 0.0
            val start = clock.currentThreadCpuTime
            for (time in times) {
                sum += sample(time).position.x
            }
            val nanos = (clock.currentThreadCpuTime - start).toDouble() / times.size
            println("round=$round keys=$KEY_COUNT method=$label cpu-ns-per-sample=$nanos checksum=$sum")
            return sum
        }
        val linear = measure("linear-scan") { time -> reference(frames, time) }
        val compiled = measure("clip") { time -> checkNotNull(clip.sample("part", time)) }
        check(linear == compiled)
    }
}

private fun reference(frames: List<SimpleKeyframe>, time: Float): ModelPose {
    var previous = frames.first()
    for (index in 1 until frames.size) {
        val next = frames[index]
        if (time <= next.time) {
            val fraction = (time.toDouble() - previous.time) / (next.time - previous.time)
            val start = previous.dataPoints
            val end = next.dataPoints
            return ModelPose(position = Vector3F(
                ((1 - fraction) * start.x + fraction * end.x).toFloat(),
                ((1 - fraction) * start.y + fraction * end.y).toFloat(),
                ((1 - fraction) * start.z + fraction * end.z).toFloat()
            ))
        }
        previous = next
    }
    return ModelPose(position = frames.last().dataPoints)
}
