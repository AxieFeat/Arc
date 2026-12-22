package arc.profiler

import arc.profiler.section.SimpleRootSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Deterministic nanosecond samples describe frame boundaries.
class ProfilerFrameTest {

    private var time = 0L
    private val profiler = SimpleProfiler(SimpleRootSection { time })

    @Test
    fun keepsPerParentPercentagesAndRepeatedLabels() {
        time = 10
        val render = profiler.start("render")
        val first = render.start("draw")
        time = 20
        first.end()
        val second = render.start("draw")
        time = 40
        second.end()
        time = 50
        render.end()
        time = 80
        val frame = profiler.end()

        val measured = frame.child.single()
        assertEquals(80L, frame.duration)
        assertEquals(40L, measured.duration)
        assertEquals(50.0, measured.usage)
        assertEquals(listOf("draw", "draw"), measured.child.map { it.name })
        assertEquals(listOf(25.0, 50.0), measured.child.map { it.usage })
        assertTrue(measured.child.all { it.root === frame })
        assertNull(frame.root)
        assertSame(frame, profiler.root.result)
        assertTrue(profiler.root.child.isEmpty())
    }

    @Test
    fun startingNewFramesNeverMutatesRetainedReports() {
        val draw = profiler.start("draw")
        time = 10
        val finished = draw.end()
        time = 20
        val first = profiler.end()
        repeat(64) {
            time += 4
            val second = profiler.end()
            assertTrue(second.child.isEmpty())
            assertEquals(4L, second.duration)
        }
        draw.reset()
        draw.start("other").end()
        draw.end()
        assertEquals(10L, finished.duration)
        assertTrue(finished.child.isEmpty())
        assertEquals(20L, first.duration)
        assertEquals(listOf("draw"), first.child.map { it.name })
        assertTrue(first.child.single().child.isEmpty())
    }

    @Test
    fun openChildrenCannotBeSilentlyLost() {
        val section = profiler.start("work")
        val nested = section.start("nested")
        assertFailsWith<IllegalArgumentException> { section.end() }
        assertFailsWith<IllegalArgumentException> { profiler.end() }
        nested.end()
        val result = section.end()
        assertSame(result, section.end())
        assertFailsWith<IllegalStateException> { section.start("late") }

        val frame = profiler.end()
        assertEquals(100.0, frame.usage)
        assertEquals(0.0, frame.child.single().usage)
        assertEquals(0.0, frame.child.single().child.single().usage)
    }

    @Test
    fun scopeImbalanceCannotConsumeItsParentOrHideTheCallbackException() {
        setProfilerContext(profiler)
        begin("parent")
        val expected = IllegalStateException("work failed")
        val failure = assertFailsWith<IllegalStateException> {
            section("managed") {
                assertFailsWith<IllegalStateException> { end("managed") }
                assertFailsWith<IllegalStateException> { setProfilerContext(profiler) }
                begin("forgotten")
                throw expected
            }
        }
        assertSame(expected, failure)
        assertTrue(failure.suppressedExceptions.single().message.orEmpty().contains("forgotten"))
        end("parent")
        val parent = end().child.single()
        assertEquals("managed", parent.child.single().name)
        assertEquals("forgotten", parent.child.single().child.single().name)
    }

    @Test
    fun throwingNestedScopesLeaveTheNextMeasurementAtRoot() {
        setProfilerContext(profiler)
        val expected = IllegalStateException("render failed")
        val failure = assertFailsWith<IllegalStateException> {
            section("outer") { section("inner") { throw expected } }
        }
        assertSame(expected, failure)
        begin("next")
        assertFailsWith<IllegalArgumentException> { end("outer") }
        assertFailsWith<IllegalArgumentException> { end() }
        endAndBegin("last")
        end("last")
        val frame = end()
        assertEquals(listOf("outer", "next", "last"), frame.child.map { it.name })
        assertEquals("inner", frame.child.first().child.single().name)
    }
}
