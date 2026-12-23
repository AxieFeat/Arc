package arc.window.glfw

import arc.input.KeyCode
import arc.input.KeyType
import org.lwjgl.glfw.GLFW
import org.lwjgl.system.MemoryUtil

internal fun glfwKeyPressed(handle: Long, key: KeyCode): Boolean {
    val token = GlfwKeys.token(key)
    if (handle == MemoryUtil.NULL || token == GLFW.GLFW_KEY_UNKNOWN) return false

    return when (key.keyType) {
        KeyType.KEY -> GLFW.glfwGetKey(handle, token) == GLFW.GLFW_PRESS
        KeyType.MOUSE -> GLFW.glfwGetMouseButton(handle, token) == GLFW.GLFW_PRESS
        KeyType.UNKNOWN -> false
    }
}
