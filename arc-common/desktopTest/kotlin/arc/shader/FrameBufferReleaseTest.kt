package arc.shader

import arc.ArcObjectProvider
import arc.graphics.DrawBuffer
import arc.graphics.Drawer
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.TextureSampler
import arc.graphics.vertex.VertexArrayBuffer
import arc.texture.Texture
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
    fun reusesArrayForEveryBlit() {
        val fixture = FrameFixture()
        val frame = SimpleFrameBuffer(fixture.context, 8, 8, false)
        try {
            frame.render(0, 0)
            assertEquals(0, fixture.uploads)
            repeat(3) { frame.render() }
            assertEquals(1, fixture.uploads)
            assertEquals(3, fixture.draws)
        } finally {
            frame.cleanup()
        }
    }

    @Test
    fun retriesAfterWriterCloseFails() {
        val fixture = FrameFixture()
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

    @Test
    fun releasesEveryOwnedResource() {
        val fixture = FrameFixture()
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

private class FrameFixture {

    var uploads = 0
        private set
    var draws = 0
        private set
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

    private val geometry = proxy<VertexArrayBuffer> { _, method ->
        check(method == CLEANUP || method == "close")
        release(GEOMETRY)
    }

    private val sampler = proxy<TextureSampler> { _, method ->
        check(method == CLEANUP)
        release(SAMPLER)
    }

    private val writer = proxy<DrawBuffer> { receiver, method ->
        when (method) {
            "addVertex", "setTexture" -> {
                receiver
            }
            "buildArray" -> {
                uploads++
                geometry
            }
            "close" -> {
                release(WRITER)
            }
            else -> {
                error("Unexpected writer call: $method")
            }
        }
    }

    private val drawer = proxy<Drawer> { _, method ->
        when (method) {
            "begin" -> {
                writer
            }
            "draw" -> {
                draws++
            }
            else -> {
                error("Unexpected drawer call: $method")
            }
        }
    }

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

    init {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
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
