package arc.d3d

import arc.ArcObjectProvider
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.CompareFunction
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.DrawerMode
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.window.Win32Window
import arc.window.WindowMetrics
import java.lang.reflect.Proxy
import java.util.concurrent.FutureTask
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/** Exercises the packets consumed by both native drivers without a Windows GPU. */
@Suppress("MagicNumber")
internal class D3dInputTest {

    private val draws = mutableListOf<IntArray>()
    private val layouts = mutableListOf<IntArray>()
    private val window = proxy<Win32Window> { method, _ ->
        when (method) {
            "getMetrics" -> WindowMetrics(64, 64, 64, 64)
            "isVsync" -> false
            else -> error("Unexpected window access: $method")
        }
    }
    private val bridge = proxy<D3dBridge> { method, args ->
        when (method) {
            "downlevel" -> false
            "begin", "present", "program", "buffer" -> null
            "draw" -> {
                draws.add((args[0] as IntArray).copyOf())
                layouts.add((args[1] as IntArray).copyOf())
                null
            }
            else -> error("Unexpected bridge call: $method")
        }
    }
    private val context = D3dContext(window, "d3d11", bridge, 1) {}

    @BeforeTest
    fun begin() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        D3dShader(context, byteArrayOf(1), byteArrayOf(1), emptyMap()).apply {
            compileShaders()
            bind()
        }
        context.beginFrame()
    }

    @Test
    fun separateVertexStreamsKeepTheirOffsetsAndAdvancePerVertex() {
        val positions = view(VertexFormatElement.POSITION, offset = 12)
        val colors = view(VertexFormatElement.COLOR, offset = 8)
        context.drawer.draw(Mesh(listOf(positions, colors)))

        val first = (positions.range.buffer as D3dBuffer).id
        val second = (colors.range.buffer as D3dBuffer).id
        assertContentEquals(intArrayOf(first, 12, 12, second, 8, 4), draws.single().copyOfRange(5, 11))
        assertContentEquals(intArrayOf(0, 0, 0, 6, 0, 1, 1, 0, 28, 0), layouts.single())
    }

    @Test
    fun instanceAndVertexInputsHaveDifferentLayoutKeys() {
        val positions = view(VertexFormatElement.POSITION)
        val colors = view(VertexFormatElement.COLOR)
        context.drawer.draw(Mesh(listOf(positions, colors)))

        val instances = InstanceBuffer.view(colors.range, colors.format, 3)
        try {
            instances.publish(3)
            context.drawer.draw(Mesh(positions), instances = instances, count = 2, firstInstance = 1)
            assertEquals(0, layouts.first().last())
            assertEquals(1, layouts.last().last())
            assertEquals(2, draws.last()[17])
            assertEquals(1, draws.last()[18])
        } finally {
            instances.cleanup()
        }

        context.drawer.draw(Mesh(positions))
        assertContentEquals(intArrayOf(0, 0, 0), draws.last().copyOfRange(8, 11))
    }

    @Test
    fun nativeTopologyMatchesEveryNonFanModeAndLinesIgnoreFaceCulling() {
        for (mode in listOf(DrawerMode.LINES, DrawerMode.LINE_STRIP, DrawerMode.TRIANGLES, DrawerMode.TRIANGLE_STRIP)) {
            context.drawer.draw(Mesh(view(VertexFormatElement.POSITION, mode)))
        }
        assertEquals(listOf(2, 3, 4, 5), draws.map { it[29] })
        assertFailsWith<UnsupportedOperationException> {
            context.drawer.draw(Mesh(view(VertexFormatElement.POSITION, DrawerMode.TRIANGLE_FAN)))
        }
        context.setCull(CullMode.FRONT_AND_BACK)
        context.drawer.draw(Mesh(view(VertexFormatElement.POSITION)))
        assertEquals(4, draws.size)
        context.drawer.draw(Mesh(view(VertexFormatElement.POSITION, DrawerMode.LINES)))
        assertEquals(5, draws.size)
        assertEquals(0, draws.last()[4] and 3)
    }

    @Test
    fun scopedDepthComparisonsRestoreInOrderAndCloseIdempotently() {
        val mesh = Mesh(view(VertexFormatElement.POSITION))
        val outer = context.beginScopedPass()
        context.setDepth(DepthState(true, true, CompareFunction.GREATER))
        val inner = context.beginScopedPass()
        context.setDepth(DepthState(true, false, CompareFunction.ALWAYS))
        assertFailsWith<IllegalStateException> { outer.close() }

        context.drawer.draw(mesh)
        inner.close()
        inner.close()
        context.drawer.draw(mesh)
        outer.close()
        context.drawer.draw(mesh)
        context.endFrame()
        outer.close()

        // Comparison field uses the same NEVER..ALWAYS order as the D3D11 and D3D12 enumerations.
        assertEquals(listOf(7, 4, 1), draws.map { (it[4] ushr 10) and 7 })
        assertEquals(listOf(4, 12, 8), draws.map { it[4] and 12 })
    }

    @Test
    fun foreignThreadAndStaleGenerationCannotMutateRasterState() {
        val task = FutureTask { runCatching { context.setCull(CullMode.FRONT) }.exceptionOrNull() }
        Thread(task).start()
        assertIs<IllegalStateException>(task.get())
        assertEquals(CullMode.NONE, context.state.cull)

        val pass = context.beginScopedPass()
        context.invalidate()
        assertFailsWith<IllegalStateException> { context.setScissor(null) }
        assertFailsWith<IllegalStateException> { pass.close() }
        pass.close()
    }

    private fun view(element: VertexFormatElement, mode: DrawerMode = DrawerMode.TRIANGLES, offset: Int = 0): VertexBufferView {
        val format = VertexFormat.builder().add(element).build()
        val size = (format.nextOffset * 3).toLong()
        val buffer = D3dBuffer(context, BufferDescription(offset + size, setOf(BufferUsage.VERTEX)))
        buffer.publish(offset.toLong(), size)
        return VertexBufferView(BufferRange(buffer, offset.toLong()), format, mode, 3)
    }

    private inline fun <reified T : Any> proxy(crossinline call: (String, Array<out Any?>) -> Any?): T {
        val type = T::class.java
        return type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
            call(method.name, args ?: emptyArray())
        })
    }
}
