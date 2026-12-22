package arc.renderer

import arc.graphics.Attachment
import arc.graphics.RenderTarget
import arc.texture.Texture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TransientGraphTest {

    private val spec = Attachment(2, 2, depthStencil = false)

    @Test
    fun deepReverseDeclarationDoesNotUseTheCallStack() {
        val length = 12_000
        val graph = RenderGraphBuilder().apply {
            import("screen")
            pass("present", setOf("t${length - 1}"), "screen") {}
            for (index in length - 1 downTo 0) {
                val name = "t$index"
                transient(name, spec)
                pass(name, if (index == 0) emptySet() else setOf("t${index - 1}"), name) {}
            }
        }

        val order = graph.order()
        assertEquals(length + 1, order.size)
        assertEquals("t0", order.first())
        assertEquals("present", order.last())
        for (index in 0 until length) {
            assertEquals("t$index", order[index])
        }
    }

    private fun chain(finalInputs: Set<String>) = RenderGraphBuilder().apply {
        import("screen")
        for (name in listOf("a", "b", "c")) {
            transient(name, spec)
        }
        pass("a", emptySet(), "a") {}
        pass("b", setOf("a"), "b") {}
        pass("c", setOf("b"), "c") {}
        pass("present", finalInputs, "screen") {}
    }

    @Test
    fun reusesStorageOnlyAfterTheLastReaderFinishes() {
        val graph = chain(setOf("c"))
        val targets = mutableListOf<Target>()
        val plan = GraphPlan(graph.compile(), graph) { Target(it).also(targets::add) }
        assertSame(plan.resources["a"], plan.resources["c"])
        assertNotSame(plan.resources["a"], plan.resources["b"])
        assertEquals(2, targets.size)
        assertEquals(32L, plan.bytes)
        plan.close()
        plan.close()
        assertTrue(targets.all { it.cleanups == 1 })
        assertEquals(0L, plan.bytes)
    }

    @Test
    fun laterReadersKeepTransientStorageLive() {
        val graph = chain(setOf("c", "a"))
        GraphPlan(graph.compile(), graph, ::Target).use { plan ->
            assertNotSame(plan.resources["a"], plan.resources["c"])
            assertNotSame(plan.resources["b"], plan.resources["c"])
            assertEquals(48L, plan.bytes)
        }
    }

    @Test
    fun partialPlanFailureFreesOnlyOwnedTargets() {
        val graph = chain(setOf("c"))
        val imported = Target(spec)
        graph.import("external", imported)
        val first = Target(spec)
        var calls = 0
        assertFailsWith<IllegalStateException> {
            GraphPlan(graph.compile(), graph) {
                check(++calls == 1) { "Injected allocation failure" }
                first
            }
        }
        assertEquals(1, first.cleanups)
        assertEquals(0, imported.cleanups)
    }

    @Test
    fun impossibleMemoryEstimateFailsBeforeAllocation() {
        val graph = RenderGraphBuilder().apply {
            import("screen")
            transient("tooLarge", Attachment(Int.MAX_VALUE, Int.MAX_VALUE))
            pass("draw", emptySet(), "tooLarge") {}
            pass("present", setOf("tooLarge"), "screen") {}
        }
        assertFailsWith<IllegalArgumentException> {
            GraphPlan(graph.compile(), graph) { error("Must not allocate an unrepresentable target") }
        }
    }

    private class Target(private val spec: Attachment) : RenderTarget {

        override val width get() = spec.width
        override val height get() = spec.height
        override val depthStencil get() = spec.depthStencil
        override val colorTexture: Texture get() = error("No GPU texture in a scheduling test")
        var cleanups = 0
            private set

        override fun resize(width: Int, height: Int): Boolean = error("Immutable test target")

        override fun cleanup() {
            cleanups++
        }
    }
}
