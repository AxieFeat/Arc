package arc.display

import arc.graphics.DrawBuffer
import arc.graphics.vertex.VertexArrayBuffer
import arc.shader.FrameBuffer
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class DisplaySurfaceTest {

    @Test
    fun rejectsInvalidDimensions() {
        assertFailsWith<IllegalArgumentException> { SimpleDisplay(0, 1) }
        assertFailsWith<IllegalArgumentException> { SimpleDisplay(1, -1) }
    }

    @Test
    fun releasesUploadedGeometryOnce() {
        val fixture = SurfaceFixture()
        val width = 20f
        val height = 10f
        val surface = fixture.create()
        surface.requireOpen()
        surface.close()
        surface.close()
        assertFailsWith<IllegalStateException> { surface.requireOpen() }
        assertEquals(listOf(OPEN, BUILD, WRITER, GEOMETRY, TARGET), fixture.events)

        assertEquals(listOf(
            listOf(0f, height, 0f, 0f, 1f), listOf(0f, 0f, 0f, 0f, 0f), listOf(width, 0f, 0f, 1f, 0f),
            listOf(0f, height, 0f, 0f, 1f), listOf(width, 0f, 0f, 1f, 0f), listOf(width, height, 0f, 1f, 1f)
        ), fixture.vertices)
        val vertexWords = fixture.vertices.sumOf { it.size }
        assertEquals(vertexWords, DISPLAY_VERTEX_WORDS)
    }

    @Test
    fun rollsBackFailedUpload() {
        val fixture = SurfaceFixture()
        val failure = fixture.fail(BUILD)
        val writer = fixture.fail(WRITER)
        val target = fixture.fail(TARGET)
        val actual = assertFailsWith<IllegalStateException> { fixture.create() }
        assertSame(failure, actual)
        assertEquals(listOf(writer, target), actual.suppressedExceptions)
        assertEquals(listOf(OPEN, BUILD, WRITER, TARGET), fixture.events)
    }

    @Test
    fun unwindsWriterCloseFailure() {
        val fixture = SurfaceFixture()
        val failure = fixture.fail(WRITER)
        val geometry = fixture.fail(GEOMETRY)
        val target = fixture.fail(TARGET)
        val actual = assertFailsWith<IllegalStateException> { fixture.create() }
        assertSame(failure, actual)
        assertEquals(listOf(geometry, target), actual.suppressedExceptions)
        assertEquals(listOf(OPEN, BUILD, WRITER, GEOMETRY, TARGET), fixture.events)
    }

    @Test
    fun unwindsWriterAcquisition() {
        val fixture = SurfaceFixture()
        val failure = fixture.fail(OPEN)
        assertSame(failure, assertFailsWith<IllegalStateException> { fixture.create() })
        assertEquals(listOf(OPEN, TARGET), fixture.events)
    }

    @Test
    fun closesTargetOnGeometryFailure() {
        val fixture = SurfaceFixture()
        val surface = fixture.create()
        val failure = fixture.fail(GEOMETRY)
        val target = fixture.fail(TARGET)
        val actual = assertFailsWith<IllegalStateException> { surface.close() }
        assertSame(failure, actual)
        assertEquals(listOf(target), actual.suppressedExceptions)
        surface.close()
        assertEquals(listOf(OPEN, BUILD, WRITER, GEOMETRY, TARGET), fixture.events)
    }
}

private class SurfaceFixture {

    val events = mutableListOf<String>()
    val vertices = mutableListOf<MutableList<Float>>()
    private val failures = mutableMapOf<String, Throwable>()

    private val target = proxy<FrameBuffer> { _, method, _ ->
        check(method == "cleanup")
        record(TARGET)
    }

    private val geometry = proxy<VertexArrayBuffer> { _, method, _ ->
        check(method == "cleanup")
        record(GEOMETRY)
    }

    private val writer = proxy<DrawBuffer> { instance, method, values ->
        when (method) {
            "addVertex" -> {
                vertices.add(values.map { it as Float }.toMutableList())
                instance
            }
            "setTexture" -> {
                vertices.last().addAll(values.map { it as Float })
                instance
            }
            BUILD -> {
                record(BUILD)
                geometry
            }
            "close" -> {
                record(WRITER)
            }
            else -> {
                error("Unexpected call: $method")
            }
        }
    }

    fun fail(event: String): Throwable = IllegalStateException(event).also { failures[event] = it }

    fun create(): DisplaySurface = DisplaySurface.create(target) {
        record(OPEN)
        writer
    }

    private fun record(event: String) {
        events.add(event)
        failures[event]?.let { throw it }
    }

    private inline fun <reified T : Any> proxy(crossinline invoke: (Any, String, Array<out Any?>) -> Any?): T {
        val type = T::class.java
        return type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { instance, method, args ->
            invoke(instance, method.name, args ?: emptyArray())
        })
    }
}

private const val WRITER = "writer"
private const val GEOMETRY = "geometry"
private const val TARGET = "target"
private const val BUILD = "buildArray"
private const val OPEN = "open"
