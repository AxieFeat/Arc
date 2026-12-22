package arc.vk.graphics

import arc.graphics.CompareFunction
import arc.graphics.StencilState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class VulkanStateTest {

    @Test
    fun repeatedDrawsReuseTheSameFixedState() {
        val fixed = VulkanState(stencil = StencilState(enabled = true))
        val dynamic = fixed.copy(stencil = fixed.stencil.copy(reference = 8, writeMask = 3))
        assertSame(fixed, fixed.pipelineState())
        assertEquals(fixed, dynamic.pipelineState())
        assertSame(dynamic.pipelineState(), dynamic.pipelineState())
        assertEquals(8, dynamic.stencil.reference)
    }

    @Test
    fun onlyDynamicStencilValuesAreExcludedFromThePipeline() {
        val state = VulkanState(stencil = StencilState(enabled = true, reference = 1, compareMask = 2))
        val reference = state.copy(stencil = state.stencil.copy(reference = 4, compareMask = 0, writeMask = 1))
        val comparison = state.copy(stencil = state.stencil.copy(comparison = CompareFunction.LESS))
        assertEquals(state.pipelineState(), reference.pipelineState())
        assertNotEquals(state.pipelineState(), comparison.pipelineState())
    }
}
