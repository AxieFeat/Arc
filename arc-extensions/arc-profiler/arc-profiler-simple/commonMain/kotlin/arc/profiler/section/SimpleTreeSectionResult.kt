package arc.profiler.section

import kotlin.math.roundToLong

internal class SimpleTreeSectionResult private constructor(
    section: SectionResult,
    override val root: TreeSectionResult?,
    override val usage: Double,
) : TreeSectionResult {

    override val name = section.name

    override val startTime = section.startTime

    override val endTime = section.endTime

    override val duration = section.duration

    override val child: List<SimpleTreeSectionResult> = if (section.child.isEmpty()) emptyList() else buildList(section.child.size) {
        for (nested in section.child) {
            val percent = if (duration == 0L) 0.0 else (nested.duration.toDouble() / duration * PERCENT_SCALE).round()
            add(SimpleTreeSectionResult(nested, root ?: this@SimpleTreeSectionResult, percent))
        }
    }

    constructor(frame: SectionResult) : this(frame, null, PERCENT_SCALE)

    override fun pretty(level: Int): String = buildString { appendSection(this, level) }

    private fun appendSection(output: StringBuilder, level: Int) {
        if (level > 0) {
            repeat(level) { output.append("  ") }
            output.append("- ").append(name)
        } else {
            output.append(name.uppercase())
        }
        output.append(": ").append((duration / NANOS_PER_MILLI).round()).append("ms, ").append(usage).append('%')

        for (nested in child) {
            output.append('\n')
            nested.appendSection(output, level + 1)
        }
    }

    override fun toString(): String = pretty()

    private companion object {

        const val NANOS_PER_MILLI = 1_000_000.0
        const val PERCENT_SCALE = 100.0

        fun Double.round(): Double = (this * PERCENT_SCALE).roundToLong() / PERCENT_SCALE
    }
}
