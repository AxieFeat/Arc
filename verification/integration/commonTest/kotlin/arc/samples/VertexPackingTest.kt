package arc.samples

import arc.Application
import arc.ArcObjectProvider
import arc.graphics.DrawBuffer
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.util.provider.register
import com.ditchoom.buffer.PlatformBuffer
import kotlinx.io.files.Path
import korlibs.math.geom.Matrix4
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class VertexPackingTest {

    @BeforeTest
    fun bootstrap() {
        val application = createApplication {
            ArcObjectProvider.register<Application.Provider>(TestApplication)
            ArcObjectProvider.register<VertexArrayBuffer.Factory>(Upload.Factory)
        }
        assertSame(TestApplication, application)
    }

    @Test
    fun packsTheControlScene() {
        val drawer = object : Drawer {

            override fun draw(buffer: VertexBuffer) = error("Unexpected draw")
            override fun draw(matrix: Matrix4, buffer: VertexBuffer) = error("Unexpected draw")
        }

        val upload = ControlFrame(0).createVertices(drawer) as Upload
        assertEquals(9, upload.vertices)
        assertEquals(216, upload.size)
        assertEquals(24, upload.format.nextOffset)
        assertEquals(12, upload.format.getOffset(1))
        assertEquals(20, upload.format.getOffset(2))
        assertEquals(-1f, upload.floatAt(0))
        assertEquals(1f, upload.floatAt(4))
        assertEquals(1f, upload.floatAt(24 + 16))

        val triangle = 6 * 24
        assertEquals(-0.4f, upload.floatAt(triangle))
        assertEquals(-0.5f, upload.floatAt(triangle + 4))
        assertContentEquals(byteArrayOf(0x13, 0x20, 0x3A, -1), upload.bytes.copyOfRange(triangle + 20, triangle + 24))
    }

    @Test
    fun appendsAfterUpload() {
        val format = VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.NORMAL)
            .add(VertexFormatElement.PADDING)
            .build()

        val buffer = DrawBuffer.of(DrawerMode.TRIANGLES, format, 8)
        val first = buffer.use {
            it.setTranslation(1f, 2f, 3f)
            it.addVertex(Matrix4().translated(1f, 1f, 1f), 1f, 1f, 1f).setNormal(-1f, 0f, 1f)
            val upload = it.buildArray() as Upload
            assertEquals(16, upload.size)
            assertEquals(3f, upload.floatAt(0))
            assertEquals(4f, upload.floatAt(4))
            assertEquals(5f, upload.floatAt(8))
            assertContentEquals(byteArrayOf(-127, 0, 127, 0), upload.bytes.copyOfRange(12, 16))

            it.addVertex(0f, 0f, 0f).setNormal(1f, 0f, 0f)
            val appended = it.buildArray() as Upload
            assertEquals(32, appended.size)
            assertContentEquals(upload.bytes, appended.bytes.copyOf(16))
            assertEquals(1f, appended.floatAt(16))
            assertFailsWith<RuntimeException> { it.addVertex(0f, 0f, 0f) }
            upload
        }

        // The upload owns a copy of the active range after the source storage is released.
        assertEquals(3f, first.floatAt(0))
        buffer.close()
        assertFailsWith<IllegalStateException> { buffer.clear() }
        assertFailsWith<IllegalStateException> { buffer.byteBuffer }
    }

    // The smoke test needs only the provider. Any use of a platform service is a failure.
    private object TestApplication : Application, Application.Provider {

        override val backend get() = error("Unexpected backend access")
        override val window get() = error("Unexpected window access")
        override val renderContext get() = error("Unexpected context access")
        override val locationSpace get() = error("Unexpected file access")

        override fun provide() = this
        override fun init() = error("Unexpected initialization")
        override fun openURL(url: String) = error("Unexpected URL access")
        override fun openFolder(folder: Path) = error("Unexpected folder access")
        override fun screenshot(folder: Path, name: String) = error("Unexpected screenshot")
        override fun close() = Unit
    }

    private class Upload(
        override val mode: DrawerMode,
        override val format: VertexFormat,
        override val vertices: Int,
        val bytes: ByteArray
    ) : VertexArrayBuffer {

        override val size = bytes.size

        fun floatAt(offset: Int): Float {
            var bits = 0
            for (index in 0 until Float.SIZE_BYTES) {
                bits = bits or ((bytes[offset + index].toInt() and 0xFF) shl (index * 8))
            }
            return Float.fromBits(bits)
        }

        override fun write(buffer: PlatformBuffer, vertices: Int) = error("Unexpected write")
        override fun bind() = Unit
        override fun unbind() = Unit
        override fun cleanup() = Unit

        object Factory : VertexArrayBuffer.Factory {

            override fun create(mode: DrawerMode, format: VertexFormat, buffer: PlatformBuffer, vertices: Int): Upload {
                assertEquals(0, buffer.position())
                assertEquals(vertices * format.nextOffset, buffer.remaining())

                return Upload(mode, format, vertices, ByteArray(buffer.remaining()) { buffer[it] })
            }
        }
    }
}
