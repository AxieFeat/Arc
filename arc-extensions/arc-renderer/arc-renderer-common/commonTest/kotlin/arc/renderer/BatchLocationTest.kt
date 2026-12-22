package arc.renderer

import arc.ArcObjectProvider
import arc.graphics.GeometryCapabilities
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("MagicNumber") // Attribute indices, limits and byte offsets define the boundary cases.
class BatchLocationTest {

    private val limits = GeometryCapabilities(
        maxBufferSize = 136, maxVertexBindings = 2, maxVertexAttributes = 16,
        maxVertexStride = 68, maxAttributeOffset = 64, instancing = true
    )

    @BeforeTest
    fun install() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun rejectsOnlyOverlappingSlots() {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.COLOR).build()
        val instance = VertexBinding(InstanceFormat.TRANSFORM_COLOR, VertexInputRate.INSTANCE)
        for (slot in 1 until limits.maxVertexAttributes) {
            val layout = VertexLayout(listOf(VertexBinding(format, locations = mapOf(1 to slot))))
            val first = layout.automaticInstanceLocation(5, limits.maxVertexAttributes)
            if (slot in 2..6) {
                assertEquals(-1, first)
                assertFailsWith<IllegalArgumentException> { layout.withInstances(instance) }
            } else {
                assertEquals(2, first)
                assertEquals(first, layout.withInstances(instance).streams.last().attributes.first().location)
            }
        }
    }

    @Test
    fun preservesPaddingInTheSnapshot() {
        val source = VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.NORMAL)
            .add(VertexFormatElement.PADDING)
            .build()
        val layout = VertexLayout(listOf(VertexBinding(source)))
        source.clear()
        source.add(VertexFormatElement.UV)
        assertEquals(3, layout.automaticInstanceLocation(5, 8))
        assertEquals(-1, layout.automaticInstanceLocation(5, 7))
        assertEquals(-1, layout.automaticInstanceLocation(Int.MAX_VALUE, Int.MAX_VALUE))
        assertEquals(3, layout.automaticInstanceLocation(Int.MAX_VALUE - 3, Int.MAX_VALUE))
        assertFailsWith<IllegalArgumentException> { layout.automaticInstanceLocation(0, 8) }
        assertFailsWith<IllegalArgumentException> { layout.automaticInstanceLocation(1, -1) }
    }

    @Test
    fun fitsOnEveryInstanceLimit() {
        val source = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val layout = VertexLayout(listOf(VertexBinding(source)))
        val instance = InstanceFormat.TRANSFORM_COLOR
        assertEquals(1, layout.batchLocation(instance, limits, 2, strideAlignment = 4))
        for (restricted in listOf(
            limits.copy(maxBufferSize = 135), limits.copy(maxVertexBindings = 1), limits.copy(maxVertexAttributes = 5),
            limits.copy(maxVertexStride = 67), limits.copy(maxAttributeOffset = 63)
        )) {
            assertEquals(-1, layout.batchLocation(instance, restricted, 2))
        }
        assertEquals(-1, layout.batchLocation(instance, limits, 2, strideAlignment = 8))
        assertEquals(-1, layout.batchLocation(instance, limits, 2, strideAlignment = 0))
        assertEquals(-1, layout.batchLocation(instance, limits.copy(maxBufferSize = Long.MAX_VALUE), Int.MAX_VALUE))
    }
}
