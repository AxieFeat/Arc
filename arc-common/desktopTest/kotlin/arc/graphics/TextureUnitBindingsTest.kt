package arc.graphics

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class TextureUnitBindingsTest {

    @Test
    fun capturesOnlySelectedUnits() {
        for (active in 0 until 8) {
            for (requested in listOf(null, emptySet(), setOf(0, 3), linkedSetOf(3, 0), setOf(active))) {
                val expected = requested?.plus(active) ?: (0 until 8).toSet()
                val visited = mutableListOf<Int>()
                val restored = mutableListOf<Int>()
                var selected = active
                val state = TextureUnitBindings.select(requested, active, available = 8).capture(
                    targets = 3,
                    select = { selected = it },
                    texture = { index -> selected * 8 + index },
                    sampler = {
                        visited.add(selected)
                        selected + 32
                    },
                )
                assertEquals(expected, visited.toSet())
                assertEquals(expected.size, visited.size)
                assertEquals(active, selected)
                selected = (active + 1) % 8
                state.restore(
                    select = { selected = it },
                    bindTexture = { target, buffer -> assertEquals(selected * 8 + target, buffer) },
                    bindSampler = { unit, name ->
                        assertEquals(selected, unit)
                        assertEquals(unit + 32, name)
                        restored.add(unit)
                    },
                )
                assertEquals(visited, restored)
                assertEquals(active, selected)
            }
        }
    }

    @Test
    fun invalidUnitDoesNotSelect() {
        assertFailsWith<IllegalArgumentException> {
            TextureUnitBindings.select(setOf(0, 3), 0, 3).capture(1, { error("Selected unit") }, { error("Read texture") }, { error("Read sampler") })
        }
    }

    @Test
    fun restoresActiveAfterFailure() {
        val original = 2
        var selected = original
        val primary = IllegalStateException("Read failed")
        val cleanup = IllegalStateException("Restore failed")
        val thrown = assertFailsWith<IllegalStateException> {
            TextureUnitBindings.select(setOf(0), original, 3).capture(
                targets = 1,
                select = { unit ->
                    selected = unit
                    if (unit == original) throw cleanup
                },
                texture = { throw primary },
                sampler = { error("Not reached") },
            )
        }
        assertSame(primary, thrown)
        assertContentEquals(arrayOf(cleanup), thrown.suppressed)
        assertEquals(original, selected)
    }
}
