package arc.d3d12

import arc.d3d.D3dDriver
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.HexFormat
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class BridgeLifecycleTest {

    @Test
    fun rejectsClosedAndForeignOwner() {
        val driver = D3dDriver(DRIVER_ID, Native)
        val windows = System.getProperty("os.name").startsWith("Windows")
        if (!windows || System.getProperty("os.arch") !in setOf("amd64", "x86_64")) {
            assertFailsWith<IllegalStateException> { driver.loadLibrary() }
            return
        }

        driver.loadLibrary()
        assertNoOwner()
        D3dDriver(DRIVER_ID, Native).loadLibrary()
        assertNoOwner()

        val failure = AtomicReference<Throwable?>()
        val worker = Thread({
            try {
                assertNoOwner()
            } catch (error: Throwable) {
                failure.set(error)
            }
        }, "arc-d3d12-owner-control")
        worker.isDaemon = true
        worker.start()
        worker.join(TIMEOUT_MILLIS)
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
        println("D3D12_PANAMA_LOADED_RESOURCE_SHA256=${resourceDigest()}")
    }

    private fun resourceDigest(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val resource = checkNotNull(D3dDriver::class.java.getResourceAsStream(NATIVE_RESOURCE)) { "Missing tested D3D12 resource" }
        DigestInputStream(resource, digest).use { input -> input.transferTo(OutputStream.nullOutputStream()) }
        return HexFormat.of().formatHex(digest.digest())
    }

    private fun assertNoOwner() {
        val original = assertFailsWith<IllegalStateException> { Native.ready(1) }
        val optedIn = assertFailsWith<IllegalStateException> { selectD3d12Bridge(panamaReady = true, panamaUpload = false).ready(1) }
        assertEquals(NO_OWNER, original.message)
        assertEquals(original.message, optedIn.message)
        val failure = assertFailsWith<IllegalStateException> { Native.rayFeatures() }
        assertEquals(NO_OWNER, failure.message)
    }

    private companion object {

        const val DRIVER_ID = "d3d12"
        const val NATIVE_RESOURCE = "/windows-x64/arc-d3d12.dll"
        const val NO_OWNER = "No active Direct3D device on this thread"
        const val TIMEOUT_MILLIS = 5_000L
    }
}
