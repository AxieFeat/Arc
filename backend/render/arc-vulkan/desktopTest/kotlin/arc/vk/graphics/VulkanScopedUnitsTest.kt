package arc.vk.graphics

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import kotlin.random.Random

class VulkanScopedUnitsTest {

    @Test
    fun recordsFirstChangePerScope() {
        val units = VulkanScopedUnits<Any>()
        val first = Any()
        val second = Any()
        val third = Any()
        val high = Int.MAX_VALUE - 1
        units.bind(high, first)
        val outer = units.mark
        units.bind(high, first, outer)
        units.bind(0, null, outer)
        assertEquals(outer, units.mark)

        units.bind(high, null, outer)
        units.bind(high, second, outer)
        units.bind(high, null, outer)
        assertEquals(outer + 1, units.mark)
        val inner = units.mark
        units.bind(high, third, inner)
        units.bind(0, first, inner)
        units.bind(0, third, inner)
        assertEquals(inner + 2, units.mark)
        units.restore(inner)
        assertNull(units[high])
        assertNull(units[0])

        units.bind(high, third, outer)
        assertEquals(inner, units.mark)
        units.restore(outer)
        assertSame(first, units[high])
        assertEquals(outer, units.mark)
    }

    @Test
    fun restoresEqualNestedMarks() {
        val units = VulkanScopedUnits<Any>()
        val first = Any()
        val second = Any()
        val outer = units.mark
        val inner = units.mark
        units.bind(2, first, inner)
        units.bind(2, second, inner)
        units.restore(inner)
        assertNull(units[2])

        units.bind(2, first, outer)
        units.restore(outer)
        units.bind(2, second)
        assertSame(second, units[2])
        units.bind(2, null)
        assertNull(units[2])
        assertEquals(0, units.mark)
    }

    @Test
    fun matchesNestedSnapshotModel() {
        val units = VulkanScopedUnits<Any>()
        val states = ArrayDeque<Pair<Int, Map<Int, Any>>>()
        val expected = mutableMapOf<Int, Any>()
        val indices = intArrayOf(0, 1, 2, 8, 256, Int.MAX_VALUE - 1)
        val objects = arrayOf(Any(), Any(), Any(), null)
        val steps = 2048
        val random = Random(steps)
        repeat(steps) {
            when {
                random.nextInt(4) == 0 && states.size < 8 -> {
                    states.addLast(units.mark to expected.toMap())
                }
                random.nextInt(3) == 0 && states.isNotEmpty() -> {
                    val (mark, snapshot) = states.removeLast()
                    units.restore(mark)
                    expected.clear()
                    expected.putAll(snapshot)
                }
                else -> {
                    val unit = indices.random(random)
                    val value = objects.random(random)
                    units.bind(unit, value, states.lastOrNull()?.first ?: -1)
                    if (value == null) expected.remove(unit) else expected[unit] = value
                }
            }
            indices.forEach { assertSame(expected[it], units[it]) }
        }
        while (states.isNotEmpty()) {
            val (mark, snapshot) = states.removeLast()
            units.restore(mark)
            indices.forEach { assertSame(snapshot[it], units[it]) }
        }
        assertEquals(0, units.mark)
    }
}
