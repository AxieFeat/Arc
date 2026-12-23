package arc.d3d11

import arc.d3d.D3dDriver
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BridgeTest {

    @Test
    fun rejectInvalidWindow() {
        val driver = D3dDriver("d3d11", Native)
        val windows = System.getProperty("os.name").startsWith("Windows")
        if (!windows || System.getProperty("os.arch") !in setOf("amd64", "x86_64")) {
            assertFailsWith<IllegalStateException> { driver.loadLibrary() }
            return
        }

        driver.loadLibrary()
        repeat(2) {
            val failure = assertFailsWith<IllegalStateException> { Native.open(0L, false) }
            assertTrue("HWND failed, HRESULT 0x80070006" in failure.message.orEmpty())
            Native.close()
        }
    }
}
