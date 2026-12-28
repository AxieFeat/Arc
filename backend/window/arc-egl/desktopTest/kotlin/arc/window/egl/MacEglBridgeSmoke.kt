package arc.window.egl

import org.lwjgl.glfw.GLFW.GLFW_CLIENT_API
import org.lwjgl.glfw.GLFW.GLFW_FALSE
import org.lwjgl.glfw.GLFW.GLFW_NO_API
import org.lwjgl.glfw.GLFW.GLFW_VISIBLE
import org.lwjgl.glfw.GLFW.glfwCreateWindow
import org.lwjgl.glfw.GLFW.glfwDestroyWindow
import org.lwjgl.glfw.GLFW.glfwInit
import org.lwjgl.glfw.GLFW.glfwTerminate
import org.lwjgl.glfw.GLFW.glfwWindowHint
import org.lwjgl.glfw.GLFWNativeCocoa.glfwGetCocoaWindow

internal object MacEglBridgeSmoke {

    @JvmStatic
    fun main(args: Array<String>) {
        check(EglNativePlatform.fromOsName(System.getProperty("os.name")) == EglNativePlatform.MACOS)
        check(glfwInit()) { "GLFW could not initialize in the macOS graphical session" }
        try {
            glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
            val window = glfwCreateWindow(64, 64, "Arc EGL bridge smoke", 0L, 0L)
            check(window != 0L) { "Unable to create the Cocoa window" }
            try {
                val nativeWindow = glfwGetCocoaWindow(window)
                check(nativeWindow != 0L)
                check(NativeEGLBridge.getNativeLayer(nativeWindow) != 0L) { "No CAMetalLayer attached" }
            } finally {
                glfwDestroyWindow(window)
            }
        } finally {
            glfwTerminate()
        }
    }
}
