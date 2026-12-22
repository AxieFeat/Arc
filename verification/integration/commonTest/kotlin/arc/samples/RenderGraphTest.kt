package arc.samples

import arc.graphics.Attachment
import arc.renderer.RenderGraphBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RenderGraphTest {

    private fun graph() = RenderGraphBuilder().apply {
        import("back")
        transient("color", Attachment(1, 1))
    }

    @Test
    fun diagnosesInvalidEdges() {
        val cycle = graph()
        cycle.pass("lighting", setOf("back"), "color") {}
        cycle.pass("composite", setOf("color"), "back") {}
        val error = assertFailsWith<IllegalArgumentException> { cycle.order() }.message.orEmpty()
        assertTrue("lighting" in error && "composite" in error)

        val missing = graph()
        missing.pass("blit", setOf("depth"), "back") {}
        assertTrue("blit" in assertFailsWith<IllegalArgumentException> { missing.order() }.message.orEmpty())

        val duplicate = graph()
        duplicate.pass("sky", emptySet(), "back") {}
        duplicate.pass("copy", emptySet(), "back") {}
        val writers = assertFailsWith<IllegalArgumentException> { duplicate.order() }.message.orEmpty()
        assertTrue("sky" in writers && "copy" in writers)
    }

    @Test
    fun sortsOnlyLivePasses() {
        val graph = graph()
        graph.pass("blit", setOf("color"), "back") {}
        graph.pass("scene", emptySet(), "color") {}
        graph.transient("unused", Attachment(1, 1))
        graph.pass("debug", emptySet(), "unused") {}
        assertEquals(listOf("scene", "blit"), graph.order())
    }
}
