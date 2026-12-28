package arc.d3d12

import arc.d3d.D3dDriver
import org.lwjgl.glfw.GLFW.GLFW_CLIENT_API
import org.lwjgl.glfw.GLFW.GLFW_FALSE
import org.lwjgl.glfw.GLFW.GLFW_NO_API
import org.lwjgl.glfw.GLFW.GLFW_PLATFORM
import org.lwjgl.glfw.GLFW.GLFW_PLATFORM_WIN32
import org.lwjgl.glfw.GLFW.GLFW_VISIBLE
import org.lwjgl.glfw.GLFW.glfwCreateWindow
import org.lwjgl.glfw.GLFW.glfwDefaultWindowHints
import org.lwjgl.glfw.GLFW.glfwDestroyWindow
import org.lwjgl.glfw.GLFW.glfwInit
import org.lwjgl.glfw.GLFW.glfwInitHint
import org.lwjgl.glfw.GLFW.glfwTerminate
import org.lwjgl.glfw.GLFW.glfwWindowHint
import org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window
import java.util.concurrent.atomic.AtomicReference

private const val NO_OWNER = "No active Direct3D device on this thread"
private const val WINDOW_SIZE = 64
private const val TIMEOUT_MILLIS = 5_000L

/** Explicit Windows GPU witness. The JavaExec main owns the hidden GLFW window and both native device generations. */
fun main() {
    check(java.lang.Boolean.getBoolean("arc.d3d12.hardwareTest")) { "The D3D12 GPU witness requires explicit opt-in" }
    check(System.getProperty("os.name").startsWith("Windows") && System.getProperty("os.arch") in setOf("amd64", "x86_64")) {
        "The D3D12 GPU witness requires Windows x64"
    }

    D3dDriver("d3d12", Native).loadLibrary()
    requireNoOwner()
    glfwInitHint(GLFW_PLATFORM, GLFW_PLATFORM_WIN32)
    check(glfwInit()) { "GLFW Win32 initialization failed" }
    try {
        glfwDefaultWindowHints()
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
        val window = glfwCreateWindow(WINDOW_SIZE, WINDOW_SIZE, "Arc D3D12 hidden Panama witness", 0L, 0L)
        check(window != 0L) { "Hidden GLFW Win32 window creation failed" }
        try {
            val hwnd = glfwGetWin32Window(window)
            check(hwnd != 0L) { "GLFW did not provide an HWND" }
            val first = verifyGeneration(hwnd)
            requireNoOwner()
            val second = verifyGeneration(hwnd)
            requireNoOwner()
            check(first.first != second.first || first.second == second.second) { "DXR features changed for the same reopened profile" }
            println("D3D12 Panama owner/reopen verified: ${first.first} features=${first.second}; ${second.first} features=${second.second}")
        } finally {
            glfwDestroyWindow(window)
        }
    } finally {
        glfwTerminate()
    }
}

private fun verifyGeneration(hwnd: Long): Pair<String, Int> {
    try {
        val profile = Native.open(hwnd, false)
        check(profile.isNotBlank()) { "Missing actual D3D12 device profile" }
        val features = Native.rayFeatures()
        check(features in 0..3) { "Unexpected DXR features: $features" }
        requireForeignFailure()
        check(Native.rayFeatures() == features) { "Foreign thread changed the owner feature result" }
        return profile to features
    } finally {
        Native.close()
    }
}

private fun requireForeignFailure() {
    val result = AtomicReference<Throwable?>()
    val worker = Thread({
        try {
            requireNoOwner()
        } catch (failure: Throwable) {
            result.set(failure)
        }
    }, "arc-d3d12-hardware-foreign")
    worker.isDaemon = true
    worker.start()
    worker.join(TIMEOUT_MILLIS)
    check(!worker.isAlive) { "Foreign-thread query did not terminate" }
    val failure = result.get()
    if (failure != null) throw IllegalStateException("Foreign-thread owner check failed", failure)
}

private fun requireNoOwner() {
    val failure = runCatching { Native.rayFeatures() }.exceptionOrNull()
    check(failure is IllegalStateException && failure.message == NO_OWNER) { "Expected no active native owner, found $failure" }
}
