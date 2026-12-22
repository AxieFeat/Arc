package arc.d3d

import arc.graphics.Attachment
import arc.window.Win32Window
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame

internal class D3dTargetRecoveryTest {

    private val originalFailure = "Retirement failed for 1"
    private val rollbackFailure = "Retirement failed for 2"
    private val live = mutableSetOf<Int>()
    private val remaining = mutableMapOf<Int, Int>()
    private val bridge = proxy<D3dBridge> { method, args ->
        when (method) {
            "downlevel" -> {
                false
            }
            "texture" -> {
                check(live.add(args[0] as Int))
                null
            }
            "release" -> {
                val id = args[0] as Int
                val failures = remaining.getOrElse(id) { 0 }
                if (failures != 0) {
                    remaining[id] = failures - 1
                    error("Retirement failed for $id")
                }
                check(live.remove(id))
                null
            }
            else -> {
                error("Unexpected native call: $method")
            }
        }
    }
    private val context = D3dContext(proxy<Win32Window> { method, _ -> error(method) }, "d3d12", bridge, 1) {}

    @Test
    fun failedRetireRollsBackResize() {
        val target = D3dTarget(context, Attachment(8, 8))
        val original = target.colorTexture
        remaining[original.id] = 1
        val failure = assertFailsWith<IllegalStateException> { target.resize(16, 16) }
        assertEquals(originalFailure, failure.message)
        assertSame(original, target.colorTexture)
        assertEquals(8, target.width)
        assertEquals(8, target.height)
        assertEquals(setOf(original.id), live)
        target.cleanup()
        assertEquals(emptySet(), live)
    }

    @Test
    fun failedRollbackCanBeRetried() {
        val target = D3dTarget(context, Attachment(8, 8))
        remaining[1] = 1
        remaining[2] = 1
        val failure = assertFailsWith<IllegalStateException> { target.resize(16, 16) }
        assertEquals(originalFailure, failure.message)
        assertEquals(listOf(rollbackFailure), failure.suppressedExceptions.map { it.message })
        assertEquals(setOf(1, 2), live)
        assertFalse(target.resize(8, 8))
        assertEquals(setOf(1), live)
        target.cleanup()
        target.cleanup()
        assertEquals(emptySet(), live)
    }

    @Test
    fun cleanupTriesBothAttachments() {
        val target = D3dTarget(context, Attachment(8, 8))
        remaining[1] = 1
        remaining[2] = 2
        assertFailsWith<IllegalStateException> { target.resize(16, 16) }
        assertFailsWith<IllegalStateException> { target.cleanup() }
        assertEquals(setOf(2), live)
        target.cleanup()
        assertEquals(emptySet(), live)
    }

    @Test
    fun failedCleanupCanBeRetried() {
        val target = D3dTarget(context, Attachment(8, 8))
        remaining[1] = 2
        remaining[2] = 2
        assertFailsWith<IllegalStateException> { target.resize(16, 16) }
        val failure = assertFailsWith<IllegalStateException> { target.cleanup() }
        assertEquals(rollbackFailure, failure.message)
        assertEquals(listOf(originalFailure), failure.suppressedExceptions.map { it.message })
        assertEquals(setOf(1, 2), live)
        target.cleanup()
        assertEquals(emptySet(), live)
    }

    private inline fun <reified T : Any> proxy(crossinline call: (String, Array<out Any?>) -> Any?): T {
        val type = T::class.java
        return type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
            call(method.name, args ?: emptyArray())
        })
    }
}
