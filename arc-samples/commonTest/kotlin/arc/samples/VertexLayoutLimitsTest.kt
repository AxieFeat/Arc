package arc.samples

import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

@Suppress("MagicNumber") // Exercise both sides of concrete attribute boundaries.
internal class VertexLayoutLimitsTest : GeometryFixture() {

    @Test
    fun checksCurrentStrideLimit() {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val layout = VertexLayout(listOf(VertexBinding(format)))
        val stream = layout.streams.single()
        val exact = context.limits.copy(maxVertexStride = stream.stride)
        assertSame(stream, layout.validatedStream(0, 0, exact))
        assertFailsWith<IllegalArgumentException> { layout.validatedStream(0, 0, exact.copy(maxVertexStride = stream.stride - 1)) }
        assertSame(stream, layout.validatedStream(0, 0, exact))
    }

    @Test
    fun matchesPerAttributeLimits() {
        val format = VertexFormat.builder()
            .add(VertexFormatElement.COLOR)
            .add(VertexFormatElement.UV)
            .add(VertexFormatElement.OVERLAY)
            .build()
        val binding = VertexBinding(format, locations = mapOf(0 to 8, 1 to 7, 2 to 0))
        val layout = VertexLayout(listOf(binding)).withInstances(InstanceFormat.TRANSFORM)
        for (index in layout.streams.indices) {
            for (base in 0L..4L) {
                for (locations in listOf(4, 7, 8, 9)) {
                    for (offset in listOf(0, 4, 11, 12, 47, 48)) {
                        val limits = context.limits.copy(maxVertexAttributes = locations, maxAttributeOffset = offset)
                        val valid = layout.streams[index].attributes.all {
                            it.location < locations && it.offset <= offset && base % it.type.size == 0L
                        }
                        val actual = runCatching { layout.validatedStream(index, base, limits) }
                        assertEquals(valid, actual.isSuccess, "binding=$index base=$base locations=$locations offset=$offset")
                    }
                }
            }
        }
    }
}
