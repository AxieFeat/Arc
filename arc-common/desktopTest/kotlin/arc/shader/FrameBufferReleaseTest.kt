package arc.shader

import arc.Arc
import arc.ArcObjectProvider
import arc.graphics.DrawBuffer
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.TextureSampler
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.texture.Texture
import arc.util.provider.register
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class FrameBufferReleaseTest {

    @Test
    fun closesUntouchedTargetOnly() {
        val fixture = FrameFixture()
        val frame = SimpleFrameBuffer(fixture.context, 8, 8, false)
        frame.cleanup()
        frame.cleanup()
        assertEquals(listOf(TARGET), fixture.releases)
        assertFailsWith<IllegalStateException> { frame.bind(true) }
    }

    @Test
    fun retriesAfterWriterCloseFails() {
        val fixture = FrameFixture()
        fixture.withWriter {
            val frame = SimpleFrameBuffer(fixture.context, 8, 8, false)
            val failure = IllegalStateException(WRITER)
            fixture.failures[WRITER] = failure
            assertSame(failure, assertFailsWith<IllegalStateException> { frame.render() })
            assertEquals(listOf(WRITER, GEOMETRY), fixture.releases)

            fixture.failures.clear()
            frame.render()
            frame.cleanup()
            assertEquals(listOf(WRITER, GEOMETRY, WRITER, GEOMETRY, SAMPLER, TARGET), fixture.releases)
        }
    }

    @Test
    fun releasesEveryOwnedResource() {
        val fixture = FrameFixture()
        fixture.withWriter {
            val frame = SimpleFrameBuffer(fixture.context, 8, 8, false)
            frame.render()
            val geometry = IllegalStateException(GEOMETRY)
            val sampler = IllegalArgumentException(SAMPLER)
            val target = IllegalArgumentException(TARGET)
            fixture.failures[GEOMETRY] = geometry
            fixture.failures[SAMPLER] = sampler
            fixture.failures[TARGET] = target

            val failure = assertFailsWith<IllegalStateException> { frame.cleanup() }
            assertSame(geometry, failure)
            assertEquals(listOf(sampler, target), failure.suppressedExceptions)
            frame.cleanup()
            assertFailsWith<IllegalStateException> { frame.clear() }
            assertEquals(listOf(WRITER, GEOMETRY, SAMPLER, TARGET), fixture.releases)
        }
    }
}

private class FrameFixture {

    val releases = mutableListOf<String>()
    val failures = mutableMapOf<String, Throwable>()

    private val texture = proxy<Texture> { _, method -> error("Unexpected texture call: $method") }
    private val target = proxy<RenderTarget> { _, method ->
        when (method) {
            "getWidth", "getHeight" -> 8
            "getResourceGeneration" -> 1L
            "getColorTexture" -> texture
            CLEANUP -> release(TARGET)
            else -> error("Unexpected target call: $method")
        }
    }

    private val geometry = proxy<VertexBuffer> { _, method ->
        check(method == CLEANUP || method == "close")
        release(GEOMETRY)
    }

    private val sampler = proxy<TextureSampler> { _, method ->
        check(method == CLEANUP)
        release(SAMPLER)
    }

    private val drawer = proxy<Drawer> { _, method -> check(method == "draw") }

    val context = proxy<RenderContext> { _, method ->
        when (method) {
            "getResourceGeneration" -> 1L
            "createRenderTarget" -> target
            "createSampler" -> sampler
            "beginScopedPass" -> AutoCloseable {}
            "getDrawer" -> drawer
            "bindTarget", "setViewport", "bindTexture", "bindSampler" -> Unit
            else -> error("Unexpected context call: $method")
        }
    }

    fun withWriter(block: () -> Unit) {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        val previous = Arc.single<DrawBuffer.Factory>()
        val factory = object : DrawBuffer.Factory {

            override fun create(mode: DrawerMode, format: VertexFormat, bufferSize: Int): DrawBuffer = proxy { receiver, method ->
                when (method) {
                    "addVertex", "setTexture" -> receiver
                    "build" -> geometry
                    "close" -> release(WRITER)
                    else -> error("Unexpected writer call: $method")
                }
            }
        }
        ArcObjectProvider.register<DrawBuffer.Factory>(factory)
        try {
            block()
        } finally {
            ArcObjectProvider.register(previous)
        }
    }

    private fun release(resource: String) {
        releases.add(resource)
        failures[resource]?.let { throw it }
    }

    private inline fun <reified T : Any> proxy(crossinline invoke: (Any, String) -> Any?): T {
        val type = T::class.java
        return type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { instance, method, _ -> invoke(instance, method.name) })
    }
}

private const val TARGET = "target"
private const val GEOMETRY = "geometry"
private const val SAMPLER = "sampler"
private const val WRITER = "writer"
private const val CLEANUP = "cleanup"
