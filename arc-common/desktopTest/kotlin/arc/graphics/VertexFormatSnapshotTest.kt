package arc.graphics

import arc.ArcObjectProvider
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.readOnlySnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class VertexFormatSnapshotTest {

    @Test
    fun detachesMutableCustomElements() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        var customName = "first"
        val element = object : VertexFormatElement by VertexFormatElement.POSITION {
            override val name get() = customName
        }
        val format = VertexFormat.builder().add(element).build()
        val first = format.readOnlySnapshot()
        customName = "second"
        val second = format.readOnlySnapshot()
        format.clear()
        assertEquals("first", first.getElement(0).name)
        assertEquals("second", second.getElement(0).name)
        assertEquals(3 * Float.SIZE_BYTES, second.nextOffset)
        assertFailsWith<UnsupportedOperationException> { second.clear() }
    }

    @Test
    fun sharesImmutableFormats() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        val source = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val first = source.readOnlySnapshot()
        assertSame(first, first.readOnlySnapshot())
        assertSame(first, source.readOnlySnapshot())
        source.add(VertexFormatElement.UV)
        assertEquals(1, first.count)
        assertEquals(2, source.readOnlySnapshot().count)
    }
}
