package arc.d3d12

import arc.d3d.D3dDriver
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class BridgeLifecycleTest {

    @Test
    fun failedOpenAndAnotherThreadHaveNoActiveDevice() {
        val driver = D3dDriver("d3d12", Native)
        val windows = System.getProperty("os.name").startsWith("Windows")
        if (!windows || System.getProperty("os.arch") !in setOf("amd64", "x86_64")) {
            assertFailsWith<IllegalStateException> { driver.loadLibrary() }
            return
        }

        driver.loadLibrary()
        assertNoOwner()
        D3dDriver("d3d12", Native).loadLibrary()
        assertNoOwner()

        val failure = AtomicReference<Throwable?>()
        val worker = Thread({
            try {
                assertNoOwner()
            } catch (error: Throwable) {
                failure.set(error)
            }
        }, "arc-d3d12-owner-control")
        val timeoutMillis = 5_000L
        worker.isDaemon = true
        worker.start()
        worker.join(timeoutMillis)
        assertFalse(worker.isAlive, "Foreign-thread query did not terminate")
        val foreignFailure = failure.get()
        if (foreignFailure != null) throw foreignFailure

        repeat(2) {
            try {
                assertFailsWith<IllegalStateException> { Native.open(0L, false) }
            } finally {
                Native.close()
            }
            assertNoOwner()
        }
    }

    private fun assertNoOwner() {
        val failure = assertFailsWith<IllegalStateException> { Native.rayFeatures() }
        assertEquals("No active Direct3D device on this thread", failure.message)
    }
}
