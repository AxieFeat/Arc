package arc.asset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AssetStackTest {

    private val first = SimpleRuntimeAsset.Factory.create(byteArrayOf(1))
    private val second = SimpleRuntimeAsset.Factory.create(byteArrayOf(2))

    @Test
    fun immutableStackRejectsMutation() {
        val input = linkedSetOf(first, second)
        val stack = SimpleAssetStack.Factory.create(input)
        input.clear()

        assertFalse(stack is MutableAssetStack<*>)
        assertFalse(stack.assets is MutableSet<*>)
        assertFalse(stack.iterator() is MutableIterator<*>)
        assertEquals(listOf(first, second), stack.toList())
        val iterator = stack.iterator()
        repeat(2) { iterator.next() }
        assertFailsWith<NoSuchElementException> { iterator.next() }
    }

    @Test
    fun mutableStackHasReadOnlyView() {
        val stack = SimpleAssetStack.MutableFactory.create(setOf(first))
        val view = stack.assets
        stack.add(second)
        stack.remove(first)

        assertFalse(view is MutableSet<*>)
        assertEquals(setOf(second), view)
        assertEquals(listOf(second), stack.toList())
        assertTrue(second in view)
        assertEquals(stack, SimpleAssetStack.Factory.create(setOf(second)))
    }
}
