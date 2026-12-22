package arc.graphics

import arc.ArcObjectProvider
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexType
import arc.graphics.vertex.VertexUsage
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

@Suppress("MagicNumber") // The literal layouts and expected bytes describe vertex records.
internal class PackedVertexWriterTest {

    private val factories = listOf(PackedDrawBuffer.Factory, NativeDrawBuffer.Factory)

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun keepsLayoutWhenTheOriginalFormatIsReused() {
        for (factory in factories) {
            val source = positionColor()
            factory.create(DrawerMode.TRIANGLES, source, 8).use { writer ->
                factory.create(DrawerMode.TRIANGLES, source, 4).use { other ->
                    assertSame(writer.format, other.format)
                }
                writer.addVertex(1f, 2f, 3f).setColor(5, 6, 7, 8)
                writer.finish()
                source.clear()
                source.add(VertexFormatElement.COLOR)
                assertFailsWith<UnsupportedOperationException> { writer.format.clear() }
                assertFailsWith<UnsupportedOperationException> { writer.format.add(VertexFormatElement.UV) }
                writer.addVertex(4f, 5f, 6f).setColor(9, 10, 11, 12)
                val packed = writer.finish()
                assertEquals(2, writer.vertexCount)
                assertEquals(32, writer.activeBytes)
                assertEquals(4f, packed.getFloat(16))
                assertContentEquals(byteArrayOf(9, 10, 11, 12), ByteArray(4) { packed[28 + it] })
                factory.create(DrawerMode.TRIANGLES, source, 2).use { colors ->
                    colors.setColor(1, 2, 3, 4)
                    assertEquals(4, colors.finish().remaining())
                    colors.setColor(5, 6, 7, 8)
                    assertEquals(8, colors.finish().remaining())
                }
            }
        }
    }

    @Test
    fun zerosExplicitPaddingAndGapsBetweenReorderedAttributes() {
        val base = VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.NORMAL)
            .add(VertexFormatElement.PADDING)
            .add(VertexFormatElement.COLOR)
            .build()
        val reordered = object : VertexFormat by base {
            override val nextOffset = 32
            override val offsets = listOf(8, 20, 23, 0)
            override fun getOffset(index: Int) = offsets[index]
        }
        for (factory in factories) {
            factory.create(DrawerMode.TRIANGLES, reordered, 8).use { writer ->
                val bytes = writer.byteBuffer
                for (offset in 0 until bytes.capacity) {
                    bytes[offset] = 0x5A.toByte()
                }
                writer.addVertex(1f, 2f, 3f).setNormal(-1f, 0f, 1f).setColor(1, 2, 3, 4)
                val packed = writer.finish()
                assertEquals(32, packed.remaining())
                assertContentEquals(byteArrayOf(1, 2, 3, 4), ByteArray(4) { packed[it] })
                assertContentEquals(ByteArray(4), ByteArray(4) { packed[4 + it] })
                assertEquals(1f, packed.getFloat(8))
                assertEquals(3f, packed.getFloat(16))
                assertContentEquals(byteArrayOf(-127, 0, 127), ByteArray(3) { packed[20 + it] })
                assertContentEquals(ByteArray(9), ByteArray(9) { packed[23 + it] })
            }
        }
    }

    @Test
    fun rejectsInvalidOffsetsAndInsufficientCapacityBeforeWriting() {
        val base = positionColor()
        for (factory in factories) {
            for (offset in listOf(-1, 13, Int.MAX_VALUE)) {
                val invalid = object : VertexFormat by base {
                    override fun getOffset(index: Int) = if (index == 1) offset else base.getOffset(index)
                }
                assertFailsWith<IllegalArgumentException> { factory.create(DrawerMode.TRIANGLES, invalid, 4).close() }
            }
            factory.create(DrawerMode.TRIANGLES, base, 3).use { writer ->
                writer.byteBuffer[0] = 42.toByte()
                assertFailsWith<PackedDrawBuffer.DrawBufferOverflowException> { writer.addVertex(1f, 2f, 3f) }
                assertEquals(42.toByte(), writer.byteBuffer[0])
                assertEquals(0, writer.finish().remaining())
            }
            factory.create(DrawerMode.TRIANGLES, base, 4).use { writer ->
                writer.addVertex(1f, 2f, 3f)
                assertFailsWith<IllegalStateException> { writer.setNormal(1f, 0f, 0f) }
                assertFailsWith<IllegalArgumentException> { writer.finish() }
                writer.setColor(1, 2, 3, 4)
                assertEquals(16, writer.finish().remaining())
                writer.clear()
                assertEquals(0, writer.activeBytes)
            }
        }
    }

    @Test
    fun matchesEncodingsByPhysicalShapeRatherThanDebugName() {
        val position = VertexFormatElement.of("Point", 0, VertexType.FLOAT, VertexUsage.POSITION, 3)
        val color = VertexFormatElement.of("Tint", 0, VertexType.UBYTE, VertexUsage.COLOR, 4)
        val format = VertexFormat.builder().add(position).add(color).build()
        val notAFloat = VertexFormat.builder().add(VertexFormatElement.of("POSITION", 0, VertexType.INT, VertexUsage.POSITION, 3)).build()
        for (factory in factories) {
            factory.create(DrawerMode.TRIANGLES, format, 4).use { writer ->
                writer.addVertex(1f, 0f, 0f).setColor(1, 2, 3, 4)
                assertEquals(16, writer.finish().remaining())
            }
            factory.create(DrawerMode.TRIANGLES, notAFloat, 3).use { writer ->
                assertFailsWith<IllegalStateException> { writer.addVertex(1f, 0f, 0f) }
                assertEquals(0, writer.finish().remaining())
            }
        }
    }

    @Test
    fun writesOverlayCoordinatesAsTwoSignedLittleEndianShorts() {
        val format = VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.UV)
            .add(VertexFormatElement.OVERLAY)
            .build()
        for (factory in factories) {
            factory.create(DrawerMode.TRIANGLES, format, 12).use { writer ->
                writer.addVertex(0f, 0f, 0f)
                assertFailsWith<IllegalStateException> { writer.setOverlay(1, 2) }
                writer.setTexture(0f, 1f).setOverlay(Short.MIN_VALUE, Short.MAX_VALUE)
                writer.addVertex(1f, 2f, 3f).setTexture(1f, 0f).setOverlay(0x1234, -2)
                val packed = writer.finish()
                assertEquals(48, packed.remaining())
                assertContentEquals(byteArrayOf(0, -128, -1, 127), ByteArray(4) { packed[20 + it] })
                assertContentEquals(byteArrayOf(0x34, 0x12, -2, -1), ByteArray(4) { packed[44 + it] })
            }
        }
    }

    private fun positionColor(): VertexFormat = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.COLOR)
        .build()
}
