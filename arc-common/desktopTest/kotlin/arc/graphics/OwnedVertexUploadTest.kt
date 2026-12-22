package arc.graphics

import arc.graphics.vertex.VertexArrayBuffer
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class OwnedVertexUploadTest {

    @Test
    fun transfersOnlyCompletedUploads() {
        val fixture = UploadFixture()
        val mesh = fixture.writer.buildAndClose { addVertex(1f, 2f, 3f) }
        assertSame(fixture.geometry, mesh)
        assertEquals(listOf(WRITE, BUILD, RELEASE_WRITER), fixture.events)
        mesh.close()
        assertEquals(RELEASE_GEOMETRY, fixture.events.last())

        val arrayFixture = UploadFixture()
        assertSame(arrayFixture.geometry, arrayFixture.writer.buildArrayAndClose())
        assertEquals(listOf(BUILD_ARRAY, RELEASE_WRITER), arrayFixture.events)
    }

    @Test
    fun releasesWriterWhenFillFails() {
        val fixture = UploadFixture()
        val failure = IllegalArgumentException(WRITE)
        val cleanup = IllegalStateException(RELEASE_WRITER)
        fixture.failures[RELEASE_WRITER] = cleanup
        val actual = assertFailsWith<IllegalArgumentException> { fixture.writer.buildAndClose { throw failure } }
        assertSame(failure, actual)
        assertEquals(listOf(cleanup), actual.suppressedExceptions)
        assertEquals(listOf(RELEASE_WRITER), fixture.events)
    }

    @Test
    fun releasesWriterOnUploadFailure() {
        val fixture = UploadFixture()
        val failure = IllegalStateException(BUILD)
        fixture.failures[BUILD] = failure
        fixture.failures[RELEASE_WRITER] = failure
        assertSame(failure, assertFailsWith<IllegalStateException> { fixture.writer.buildAndClose() })
        assertEquals(emptyList(), failure.suppressedExceptions)
        assertEquals(listOf(BUILD, RELEASE_WRITER), fixture.events)
    }

    @Test
    fun unwindsArrayOnWriterFailure() {
        val fixture = UploadFixture()
        val primary = IllegalStateException(RELEASE_WRITER)
        val cleanup = IllegalArgumentException(RELEASE_GEOMETRY)
        fixture.failures[RELEASE_WRITER] = primary
        fixture.failures[RELEASE_GEOMETRY] = cleanup
        val actual = assertFailsWith<IllegalStateException> { fixture.writer.buildArrayAndClose() }
        assertSame(primary, actual)
        assertEquals(listOf(cleanup), actual.suppressedExceptions)
        assertEquals(listOf(BUILD_ARRAY, RELEASE_WRITER, RELEASE_GEOMETRY), fixture.events)
    }
}

private class UploadFixture {

    val events = mutableListOf<String>()
    val failures = mutableMapOf<String, Throwable>()

    val geometry = mock<VertexArrayBuffer> { _, method ->
        check(method == "close")
        record(RELEASE_GEOMETRY)
    }

    val writer = mock<DrawBuffer> { receiver, method ->
        when (method) {
            "addVertex" -> {
                record(WRITE)
                receiver
            }
            BUILD, BUILD_ARRAY -> {
                record(method)
                geometry
            }
            "close" -> {
                record(RELEASE_WRITER)
            }
            else -> {
                error("Unexpected call: $method")
            }
        }
    }

    private fun record(event: String) {
        events.add(event)
        failures[event]?.let { throw it }
    }

    private inline fun <reified T : Any> mock(crossinline block: (Any, String) -> Any?): T {
        val type = T::class.java
        return type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { receiver, method, _ -> block(receiver, method.name) })
    }
}

private const val WRITE = "write"
private const val BUILD = "build"
private const val BUILD_ARRAY = "buildArray"
private const val RELEASE_WRITER = "release writer"
private const val RELEASE_GEOMETRY = "release geometry"
