@file:JvmSynthetic

package arc.profiler

import arc.profiler.section.ActiveSection
import arc.profiler.section.SectionResult
import arc.profiler.section.TreeSectionResult
import kotlin.jvm.JvmSynthetic

private var context: Profiler? = null
private val sectionStack = ArrayDeque<ActiveSection>()

private fun profiler(): Profiler = context ?: Profiler.create().also { context = it }

private fun current(): ActiveSection = sectionStack.lastOrNull() ?: profiler().root

/**
 * Select the profiler used by the top-level scope functions on the profiling thread.
 * This only resets the scope stack; it does not end sections in the old profiler.
 *
 * @param profiler Profiler to use for subsequent scopes.
 */
@JvmSynthetic
fun setProfilerContext(profiler: Profiler) {
    context = profiler
    sectionStack.clear()
}

/**
 * Measure [callback] in a named section, even if it throws.
 * Nested calls to [section] are closed in reverse order.
 *
 * @param name Label for this invocation.
 * @param callback Work to measure.
 * @return Completed measurement.
 */
@JvmSynthetic
fun section(name: String, callback: () -> Unit): SectionResult {
    begin(name)
    val result: SectionResult
    try {
        callback()
    } finally {
        result = end(name)
    }
    return result
}

/**
 * Start a child of the current section.
 *
 * @param name Label for this invocation.
 * @return The active child.
 */
@JvmSynthetic
fun begin(name: String): ActiveSection = current().start(name).also(sectionStack::addLast)

/**
 * End the current section and start a sibling.
 *
 * @param name Label for the new section.
 * @return The active sibling.
 */
@JvmSynthetic
fun endAndBegin(name: String): ActiveSection {
    end(current().name)
    return begin(name)
}

/**
 * End the named section at the top of the scope stack.
 *
 * @param name Expected label of the current section.
 * @return Completed measurement.
 */
@JvmSynthetic
fun end(name: String): SectionResult {
    val current = current()
    require(current.name == name) { "Trying to end section '$name', but current is '${current.name}'" }

    val result = current.end()
    if (sectionStack.isNotEmpty()) sectionStack.removeLast()
    return result
}

/**
 * End the current frame after closing its scopes and begin timing the next frame.
 *
 * @return A stable tree of this frame's measurements.
 */
@JvmSynthetic
fun end(): TreeSectionResult {
    require(sectionStack.isEmpty()) { "End '${sectionStack.last().name}' before ending the frame" }
    return profiler().end()
}
