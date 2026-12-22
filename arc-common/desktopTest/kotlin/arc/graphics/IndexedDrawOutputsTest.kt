package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals

class IndexedDrawOutputsTest {

    @Test
    fun broadcastsOnlyCommonFields() {
        val state = IndexedDrawOutputs.capture(
            count = 3, indexedBlend = true,
            enable = { it == 1 }, colorMask = { 1 shl it },
            parameter = { slot, component -> if (component < 4) component else slot + component },
        )
        val enables = mutableListOf<Int>()
        val masks = mutableListOf<Int>()
        val factors = mutableListOf<Int>()
        val equations = mutableListOf<Int>()
        state.restore(
            enable = { slot, flag ->
                assertEquals(slot == 1, flag)
                enables.add(slot)
            },
            colorMask = { slot, red, green, blue, alpha ->
                assertEquals(listOf(slot == 0, slot == 1, slot == 2, false), listOf(red, green, blue, alpha))
                masks.add(slot)
            },
            blend = { slot, source, destination, sourceAlpha, destinationAlpha ->
                assertEquals(listOf(0, 1, 2, 3), listOf(source, destination, sourceAlpha, destinationAlpha))
                factors.add(slot)
            },
            equation = { slot, color, alpha ->
                assertEquals(slot + 4, color)
                assertEquals(color + 1, alpha)
                equations.add(slot)
            },
        )
        assertEquals(listOf(0, 1, 2), enables)
        assertEquals(enables, masks)
        assertEquals(listOf(-1), factors)
        assertEquals(enables, equations)
    }

    @Test
    fun oldProfileReadsGlobalBlend() {
        val slots = mutableListOf<Int>()
        val state = IndexedDrawOutputs.capture(
            count = 3, indexedBlend = false, enable = { true }, colorMask = { 0 },
            parameter = { slot, component ->
                assertEquals(-1, slot)
                slots.add(component)
                component
            },
        )
        assertEquals((0 until COMPONENTS).toList(), slots)
        slots.clear()
        state.restore(
            enable = { slot, _ -> slots.add(slot) },
            colorMask = { slot, _, _, _, _ -> slots.add(slot) },
            blend = { slot, _, _, _, _ -> slots.add(slot) },
            equation = { slot, _, _ -> slots.add(slot) },
        )
        assertEquals(listOf(-1, -1, -1, -1), slots)
    }

    private companion object {

        const val COMPONENTS = 6
    }
}
