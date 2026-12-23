package arc.graphics

import arc.ArcObjectProvider
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import com.ditchoom.buffer.PlatformBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class ImmediateVertexArrayTest {

    @Test
    fun preservesOnlyTouchedBindings() {
        val driver = Driver()
        val allocation = driver.construct()
        assertEquals(listOf(CREATE, "array:3", "upload", ATTRIBUTES, RESTORE_BUFFER, RESTORE_ARRAY), driver.calls)
        allocation.bind()
        assertEquals(3, driver.selectedArray)
        allocation.close()
        allocation.close()
        assertEquals(listOf(DELETE_ARRAY, RELEASE), driver.calls.takeLast(2))
        assertFailsWith<IllegalStateException> { allocation.bind() }
    }

    @Test
    fun namedSetupNeverBindsOrQueries() {
        val driver = Driver()
        driver.named = true
        driver.construct().use {
            assertEquals(1, driver.selectedArray)
            assertEquals(listOf(CREATE, NAMED), driver.calls)
        }
        assertEquals(0, driver.reads)
        assertEquals(listOf(DELETE_ARRAY, RELEASE), driver.calls.takeLast(2))
    }

    @Test
    fun namedSetupRollsBackOnFailure() {
        val driver = Driver()
        driver.named = true
        val primary = IllegalStateException(NAMED)
        driver.errors[NAMED] = primary
        driver.errors[DELETE_ARRAY] = IllegalStateException(DELETE_ARRAY)
        assertSame(primary, assertFailsWith<IllegalStateException> { driver.construct() })
        assertSame(driver.errors[DELETE_ARRAY], primary.suppressed.single())
        assertEquals(listOf(CREATE, NAMED, DELETE_ARRAY, RELEASE), driver.calls)
        assertEquals(0, driver.reads)
    }

    @Test
    fun failedGenerationReleasesUpload() {
        for (throws in listOf(false, true)) {
            val driver = Driver()
            driver.name = 0
            if (throws) driver.errors[CREATE] = IllegalStateException("Driver failed")
            assertFailsWith<IllegalStateException> { driver.construct() }
            assertEquals(listOf(CREATE, RELEASE), driver.calls)
        }
    }

    @Test
    fun rollbackKeepsAllFailures() {
        val driver = Driver()
        val steps = listOf(ATTRIBUTES, RESTORE_BUFFER, RESTORE_ARRAY, DELETE_ARRAY, RELEASE)
        steps.forEach { step -> driver.errors[step] = IllegalStateException(step) }
        val error = assertFailsWith<IllegalStateException> { driver.construct() }
        assertSame(driver.errors[ATTRIBUTES], error)
        assertEquals(listOf(RESTORE_BUFFER, RESTORE_ARRAY, DELETE_ARRAY), error.suppressed.map { it.message })
        assertSame(driver.errors[RELEASE], error.suppressed.last().suppressed.single())
        assertEquals(steps, driver.calls.takeLast(steps.size))
    }

    @Test
    fun failedOwnerCheckCanBeRetried() {
        val driver = Driver()
        var owner = true
        var live = true
        val array = driver.construct {
            check(owner) { "Wrong thread" }
            live
        }
        owner = false
        assertFailsWith<IllegalStateException> { array.close() }
        owner = true
        live = false
        array.close()
        array.close()
        assertEquals(RELEASE, driver.calls.last())
        assertEquals(0, driver.calls.count { it.startsWith("delete:") })
    }

    @Test
    fun failedUploadMakesNoArray() {
        val driver = Driver()
        val failure = IllegalStateException("Data creation failed")
        val thrown = assertFailsWith<IllegalStateException> {
            ImmediateVertexArray<VertexBuffer>(driver, { true }) { throw failure }
        }
        assertSame(failure, thrown)
        assertEquals(emptyList(), driver.calls)
    }

    @Test
    fun repeatedFailureIsNotSuppressed() {
        val driver = Driver()
        val failure = IllegalStateException("Same failure")
        for (step in listOf(ATTRIBUTES, RESTORE_BUFFER, RESTORE_ARRAY, DELETE_ARRAY, RELEASE)) {
            driver.errors[step] = failure
        }
        assertSame(failure, assertFailsWith<IllegalStateException> { driver.construct() })
        assertEquals(0, failure.suppressed.size)
    }

    private class Driver : ImmediateVertexArray.Commands<VertexBuffer> {

        var named = false
        var reads = 0
        var selectedArray = 1
        private var selectedBuffer = 2
        var name = 3
        val calls = mutableListOf<String>()
        val errors = mutableMapOf<String, Throwable>()

        fun construct(current: () -> Boolean = { true }) = ImmediateVertexArray(this, current) {
            object : VertexBuffer {

                override val mode = DrawerMode.TRIANGLES
                override val resourceGeneration = 1L
                override val format = layout
                override val vertices = 0
                override val size = 0

                override fun bind() {
                    event("upload")
                    selectedBuffer = 4
                }

                override fun unbind() {
                    error("Not expected")
                }

                override fun cleanup() {
                    event(RELEASE)
                }

                override fun write(buffer: PlatformBuffer, vertices: Int) {
                    error("Not expected")
                }
            }
        }

        override fun array(): Int {
            reads++
            return selectedArray
        }

        override fun buffer(): Int {
            reads++
            return selectedBuffer
        }

        override fun configureNamed(name: Int, data: VertexBuffer): Boolean {
            if (!named) return false
            assertSame(layout, data.format)
            event(NAMED)
            return true
        }

        override fun create(): Int {
            event(CREATE)
            return name
        }

        override fun bindArray(name: Int) {
            event("array:$name")
            selectedArray = name
        }

        override fun bindBuffer(name: Int) {
            event("buffer:$name")
            selectedBuffer = name
        }

        override fun attributes(format: VertexFormat) {
            assertSame(layout, format)
            assertEquals(name, selectedArray)
            assertEquals(4, selectedBuffer)
            event(ATTRIBUTES)
        }

        override fun delete(name: Int) {
            event("delete:$name")
        }

        private fun event(step: String) {
            calls.add(step)
            errors[step]?.let { throw it }
        }
    }

    private companion object {

        const val RELEASE = "release"
        const val CREATE = "create"
        const val NAMED = "named"
        const val ATTRIBUTES = "attributes"
        const val RESTORE_BUFFER = "buffer:2"
        const val RESTORE_ARRAY = "array:1"
        const val DELETE_ARRAY = "delete:3"

        val layout: VertexFormat by lazy {
            ArcObjectProvider.install()
            ArcObjectProvider.bootstrap()
            VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        }
    }
}
