package arc.d3d12

import arc.d3d.D3dDriver
import arc.graphics.GraphicsDriver
import arc.window.Win32SurfaceRequest
import java.io.File
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReadyDriverTest {

    @Test
    fun initializesDefaultDriver() {
        verifyDriver(false)
    }

    @Test
    fun initializesOptInDriver() {
        verifyDriver(true)
    }

    @Test
    fun initializesUploadDriver() {
        verifyDriver(false, true)
    }

    @Test
    fun initializesBothDrivers() {
        verifyDriver(true, true)
    }

    private fun verifyDriver(ready: Boolean, upload: Boolean = false) {
        // Gradle workers can hide the test runtime behind a class loader. Pass only the probe's module roots.
        val roots = listOf(
            ReadyDriverProbe::class.java,
            Direct3D12::class.java,
            D3dDriver::class.java,
            Win32SurfaceRequest::class.java,
            GraphicsDriver::class.java,
            Pair::class.java,
        )
        val classpath = roots.joinToString(File.pathSeparator) { Path.of(it.protectionDomain.codeSource.location.toURI()).toString() }
        val executable = if (System.getProperty("os.name").startsWith("Windows")) "java.exe" else "java"
        val command = mutableListOf(Path.of(System.getProperty("java.home"), "bin", executable).toString())
        if (ready) command.add("-Darc.d3d12.panama.ready=true")
        if (upload) command.add("-Darc.d3d12.panama.upload=true")
        command.addAll(listOf("-cp", classpath, ReadyDriverProbe::class.java.name, ready.toString(), upload.toString()))
        val process = ProcessBuilder(command).inheritIO().start()
        try {
            assertTrue(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS), "D3D12 driver initialization timed out")
            assertEquals(0, process.exitValue(), "Unexpected D3D12 native route")
        } finally {
            if (process.isAlive) process.destroy()
        }
    }

    private companion object {

        const val TIMEOUT_SECONDS = 30L
    }
}
