package arc.samples

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GeometryDraw
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import arc.graphics.vertex.VertexType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

internal class InstanceLayoutTest : GeometryFixture() {

    private val position get() = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    private val color get() = VertexFormat.builder().add(VertexFormatElement.COLOR).build()

    @Test
    fun cachesOnlyStableSnapshots() {
        val base = VertexLayout(listOf(VertexBinding(position)))
        val instance = color
        val initial = base.withInstances(instance)
        assertSame(initial, base.withInstances(instance))
        val explicit = VertexBinding(instance, VertexInputRate.INSTANCE, mapOf(0 to 4))
        assertEquals(4, base.withInstances(explicit).streams.last().attributes.single().location)
        assertSame(initial, base.withInstances(instance))
        assertFailsWith<IllegalArgumentException> { base.withInstances(explicit.copy(locations = mapOf(0 to 0))) }

        instance.add(VertexFormatElement.UV)
        val changed = base.withInstances(instance)
        assertNotSame(initial, changed)
        assertSame(changed, base.withInstances(instance))
        assertEquals(4, initial.streams.last().stride)
        assertEquals(2, changed.streams.last().attributes.size)
        instance.clear()
        assertFailsWith<IllegalArgumentException> { base.withInstances(instance) }
        instance.add(VertexFormatElement.COLOR)
        assertEquals(initial, base.withInstances(instance))
        assertNotSame(initial, base.withInstances(instance))
    }

    @Test
    fun preservesLayoutKeyEquality() {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.COLOR).build()
        fun layout(first: Int, second: Int) = VertexLayout(listOf(VertexBinding(format, locations = mapOf(0 to first, 1 to second))))

        // Under the ordinary list hash these different two-attribute layouts collide.
        val secondLocation = 40
        val shiftedLocation = 9
        val original = layout(0, secondLocation)
        val equivalent = layout(0, secondLocation)
        val shifted = layout(1, shiftedLocation)
        val shiftedCopy = layout(1, shiftedLocation)
        val pipelines = mapOf(original to "original", shifted to "shifted")
        original.withInstances(color)
        format.clear()

        assertNotSame(original, equivalent)
        assertEquals(2, pipelines.size)
        assertEquals(original.hashCode(), equivalent.hashCode())
        assertEquals("original", pipelines[equivalent])
        assertEquals("shifted", pipelines[shiftedCopy])
    }

    @Test
    fun resolvesDelegatedFormats() {
        val base = VertexLayout(listOf(VertexBinding(position)))
        val source = color
        var offset = 0
        val format = object : VertexFormat by source {

            override val nextOffset = 8
            override fun getOffset(index: Int): Int = offset
        }
        val original = base.withInstances(format)
        offset = 4
        val changed = base.withInstances(format)
        assertEquals(0, original.streams.last().attributes.single().offset)
        assertEquals(4, changed.streams.last().attributes.single().offset)
        offset = 8
        assertFailsWith<IllegalArgumentException> { base.withInstances(format) }
    }

    @Test
    fun observesForeignElementEdits() {
        val base = VertexLayout(listOf(VertexBinding(position)))
        var encoding = VertexType.UBYTE
        val element = object : VertexFormatElement by VertexFormatElement.COLOR {
            override val type get() = encoding
        }
        val format = VertexFormat.builder().add(element).build()
        val before = base.withInstances(format)
        encoding = VertexType.BYTE
        val after = base.withInstances(format)
        assertEquals(VertexType.UBYTE, before.streams.last().attributes.single().type)
        assertEquals(VertexType.BYTE, after.streams.last().attributes.single().type)
    }

    @Test
    fun validatesEachPreparedDraw() {
        val format = position
        val section = MeshSection(0, 1)
        device.createBuffer(BufferDescription(format.nextOffset.toLong(), setOf(BufferUsage.VERTEX))).use { vertex ->
            val mesh = Mesh(VertexBufferView(BufferRange(vertex), format, vertices = 1))
            InstanceBuffer.create(color, 1, device = device).use { instances ->
                val first = GeometryDraw(mesh, section, instances, 1, 0)
                val second = GeometryDraw(mesh, section, instances, 1, 0)
                assertSame(first.layout, second.layout)
                assertFailsWith<IllegalArgumentException> { second.validate(device) }
                packed(format.nextOffset) { vertex.write(it) }
                instances.update { add(byteArrayOf(1, 2, 3, 4)) }
                second.validate(device)
                context.limits = context.limits.copy(maxVertexBindings = 1)
                assertFailsWith<IllegalArgumentException> { first.validate(device) }
                context.limits = context.limits.copy(maxVertexBindings = 2)
                instances.update {}
                assertFailsWith<IllegalArgumentException> { second.validate(device) }
            }
        }
    }
}
