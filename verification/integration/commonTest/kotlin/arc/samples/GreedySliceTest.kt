package arc.samples

import arc.renderer.GreedySlice
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class GreedySliceTest {

    @Test
    fun preservesHolesAndLighting() {
        val slice = GreedySlice(16)
        val random = Random(42)
        repeat(64) {
            val data = IntArray(256) { random.nextInt(4) }
            val decoded = IntArray(256)
            data.forEachIndexed { index, key -> slice[index % 16, index / 16] = key }
            slice.drain { u, v, width, height, key ->
                for (row in v until v + height) {
                    for (column in u until u + width) {
                        val index = row * 16 + column
                        assertEquals(0, decoded[index])
                        decoded[index] = key
                    }
                }
            }
            assertContentEquals(data, decoded)
            slice.drain { _, _, _, _, _ -> error("Slice was not cleared") }
        }
    }
}
