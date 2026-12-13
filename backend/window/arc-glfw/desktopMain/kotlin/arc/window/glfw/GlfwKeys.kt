package arc.window.glfw

import arc.input.KeyCode
import arc.input.KeyType
import arc.window.KeySymbol
import org.lwjgl.glfw.GLFW

/**
 * Translate GLFW input tokens in both directions. Never pass an Arc ID to a native query.
 */
object GlfwKeys {

    private val keys = Array(GLFW.GLFW_KEY_LAST + 1) { KeyCode.UNKNOWN }
    private val buttons = Array(GLFW.GLFW_MOUSE_BUTTON_LAST + 1) { KeyCode.UNKNOWN }
    private val symbols = Array(keys.size) { KeySymbol.UNKNOWN }
    private val tokens = IntArray(KeyCode.entries.size) { GLFW.GLFW_KEY_UNKNOWN }

    init {
        bind(KeyCode.MOUSE_LEFT, GLFW.GLFW_MOUSE_BUTTON_1)
        bind(KeyCode.MOUSE_RIGHT, GLFW.GLFW_MOUSE_BUTTON_2)
        bind(KeyCode.MOUSE_MIDDLE, GLFW.GLFW_MOUSE_BUTTON_3)
        bind(KeyCode.MOUSE_BACK, GLFW.GLFW_MOUSE_BUTTON_4)
        bind(KeyCode.MOUSE_FORWARD, GLFW.GLFW_MOUSE_BUTTON_5)
        bind(KeyCode.KEY_ESCAPE, GLFW.GLFW_KEY_ESCAPE, KeySymbol.ESCAPE)
        bind(KeyCode.KEY_LMETA, GLFW.GLFW_KEY_LEFT_SUPER)
        bind(KeyCode.KEY_RMETA, GLFW.GLFW_KEY_RIGHT_SUPER)
        bind(KeyCode.KEY_LCONTROL, GLFW.GLFW_KEY_LEFT_CONTROL)
        bind(KeyCode.KEY_RCONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL)
        bind(KeyCode.KEY_LSHIFT, GLFW.GLFW_KEY_LEFT_SHIFT)
        bind(KeyCode.KEY_RSHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT)
        bind(KeyCode.KEY_LMENU, GLFW.GLFW_KEY_LEFT_ALT)
        bind(KeyCode.KEY_RMENU, GLFW.GLFW_KEY_RIGHT_ALT)
        bind(KeyCode.KEY_MENU, GLFW.GLFW_KEY_MENU)
        bind(KeyCode.KEY_MINUS, GLFW.GLFW_KEY_MINUS)
        bind(KeyCode.KEY_EQUALS, GLFW.GLFW_KEY_EQUAL)
        bind(KeyCode.KEY_BACKSPACE, GLFW.GLFW_KEY_BACKSPACE, KeySymbol.BACKSPACE)
        bind(KeyCode.KEY_ENTER, GLFW.GLFW_KEY_ENTER, KeySymbol.ENTER)
        bind(KeyCode.KEY_TAB, GLFW.GLFW_KEY_TAB, KeySymbol.TAB)
        bind(KeyCode.KEY_LBRACKET, GLFW.GLFW_KEY_LEFT_BRACKET)
        bind(KeyCode.KEY_RBRACKET, GLFW.GLFW_KEY_RIGHT_BRACKET)
        bind(KeyCode.KEY_SEMICOLON, GLFW.GLFW_KEY_SEMICOLON)
        bind(KeyCode.KEY_APOSTROPHE, GLFW.GLFW_KEY_APOSTROPHE)
        bind(KeyCode.KEY_GRAVE, GLFW.GLFW_KEY_GRAVE_ACCENT)
        bind(KeyCode.KEY_BACKSLASH, GLFW.GLFW_KEY_BACKSLASH)
        bind(KeyCode.KEY_COMMA, GLFW.GLFW_KEY_COMMA)
        bind(KeyCode.KEY_PERIOD, GLFW.GLFW_KEY_PERIOD)
        bind(KeyCode.KEY_SLASH, GLFW.GLFW_KEY_SLASH)
        bind(KeyCode.KEY_MULTIPLY, GLFW.GLFW_KEY_KP_MULTIPLY)
        bind(KeyCode.KEY_SPACE, GLFW.GLFW_KEY_SPACE, KeySymbol.SPACE)
        bind(KeyCode.KEY_CAPITAL, GLFW.GLFW_KEY_CAPS_LOCK)
        bind(KeyCode.KEY_LEFT, GLFW.GLFW_KEY_LEFT, KeySymbol.LEFT)
        bind(KeyCode.KEY_UP, GLFW.GLFW_KEY_UP, KeySymbol.UP)
        bind(KeyCode.KEY_RIGHT, GLFW.GLFW_KEY_RIGHT, KeySymbol.RIGHT)
        bind(KeyCode.KEY_DOWN, GLFW.GLFW_KEY_DOWN, KeySymbol.DOWN)
        bind(KeyCode.KEY_NUMLOCK, GLFW.GLFW_KEY_NUM_LOCK)
        bind(KeyCode.KEY_SCROLL, GLFW.GLFW_KEY_SCROLL_LOCK)
        bind(KeyCode.KEY_SUBTRACT, GLFW.GLFW_KEY_KP_SUBTRACT)
        bind(KeyCode.KEY_ADD, GLFW.GLFW_KEY_KP_ADD)
        bind(KeyCode.KEY_DIVIDE, GLFW.GLFW_KEY_KP_DIVIDE)
        bind(KeyCode.KEY_DECIMAL, GLFW.GLFW_KEY_KP_DECIMAL)
        bind(KeyCode.KEY_NUMPAD0, GLFW.GLFW_KEY_KP_0)
        bind(KeyCode.KEY_NUMPAD1, GLFW.GLFW_KEY_KP_1)
        bind(KeyCode.KEY_NUMPAD2, GLFW.GLFW_KEY_KP_2)
        bind(KeyCode.KEY_NUMPAD3, GLFW.GLFW_KEY_KP_3)
        bind(KeyCode.KEY_NUMPAD4, GLFW.GLFW_KEY_KP_4)
        bind(KeyCode.KEY_NUMPAD5, GLFW.GLFW_KEY_KP_5)
        bind(KeyCode.KEY_NUMPAD6, GLFW.GLFW_KEY_KP_6)
        bind(KeyCode.KEY_NUMPAD7, GLFW.GLFW_KEY_KP_7)
        bind(KeyCode.KEY_NUMPAD8, GLFW.GLFW_KEY_KP_8)
        bind(KeyCode.KEY_NUMPAD9, GLFW.GLFW_KEY_KP_9)
        bind(KeyCode.KEY_A, GLFW.GLFW_KEY_A, KeySymbol.A)
        bind(KeyCode.KEY_B, GLFW.GLFW_KEY_B)
        bind(KeyCode.KEY_C, GLFW.GLFW_KEY_C, KeySymbol.C)
        bind(KeyCode.KEY_D, GLFW.GLFW_KEY_D)
        bind(KeyCode.KEY_E, GLFW.GLFW_KEY_E)
        bind(KeyCode.KEY_F, GLFW.GLFW_KEY_F)
        bind(KeyCode.KEY_G, GLFW.GLFW_KEY_G)
        bind(KeyCode.KEY_H, GLFW.GLFW_KEY_H)
        bind(KeyCode.KEY_I, GLFW.GLFW_KEY_I)
        bind(KeyCode.KEY_J, GLFW.GLFW_KEY_J)
        bind(KeyCode.KEY_K, GLFW.GLFW_KEY_K)
        bind(KeyCode.KEY_L, GLFW.GLFW_KEY_L)
        bind(KeyCode.KEY_M, GLFW.GLFW_KEY_M)
        bind(KeyCode.KEY_N, GLFW.GLFW_KEY_N)
        bind(KeyCode.KEY_O, GLFW.GLFW_KEY_O)
        bind(KeyCode.KEY_P, GLFW.GLFW_KEY_P)
        bind(KeyCode.KEY_Q, GLFW.GLFW_KEY_Q)
        bind(KeyCode.KEY_R, GLFW.GLFW_KEY_R)
        bind(KeyCode.KEY_S, GLFW.GLFW_KEY_S)
        bind(KeyCode.KEY_T, GLFW.GLFW_KEY_T)
        bind(KeyCode.KEY_U, GLFW.GLFW_KEY_U)
        bind(KeyCode.KEY_V, GLFW.GLFW_KEY_V, KeySymbol.V)
        bind(KeyCode.KEY_W, GLFW.GLFW_KEY_W)
        bind(KeyCode.KEY_X, GLFW.GLFW_KEY_X, KeySymbol.X)
        bind(KeyCode.KEY_Y, GLFW.GLFW_KEY_Y, KeySymbol.Y)
        bind(KeyCode.KEY_Z, GLFW.GLFW_KEY_Z, KeySymbol.Z)
        bind(KeyCode.KEY_0, GLFW.GLFW_KEY_0)
        bind(KeyCode.KEY_1, GLFW.GLFW_KEY_1)
        bind(KeyCode.KEY_2, GLFW.GLFW_KEY_2)
        bind(KeyCode.KEY_3, GLFW.GLFW_KEY_3)
        bind(KeyCode.KEY_4, GLFW.GLFW_KEY_4)
        bind(KeyCode.KEY_5, GLFW.GLFW_KEY_5)
        bind(KeyCode.KEY_6, GLFW.GLFW_KEY_6)
        bind(KeyCode.KEY_7, GLFW.GLFW_KEY_7)
        bind(KeyCode.KEY_8, GLFW.GLFW_KEY_8)
        bind(KeyCode.KEY_9, GLFW.GLFW_KEY_9)
        bind(KeyCode.KEY_F1, GLFW.GLFW_KEY_F1)
        bind(KeyCode.KEY_F2, GLFW.GLFW_KEY_F2)
        bind(KeyCode.KEY_F3, GLFW.GLFW_KEY_F3)
        bind(KeyCode.KEY_F4, GLFW.GLFW_KEY_F4)
        bind(KeyCode.KEY_F5, GLFW.GLFW_KEY_F5)
        bind(KeyCode.KEY_F6, GLFW.GLFW_KEY_F6)
        bind(KeyCode.KEY_F7, GLFW.GLFW_KEY_F7)
        bind(KeyCode.KEY_F8, GLFW.GLFW_KEY_F8)
        bind(KeyCode.KEY_F9, GLFW.GLFW_KEY_F9)
        bind(KeyCode.KEY_F10, GLFW.GLFW_KEY_F10)
        bind(KeyCode.KEY_F11, GLFW.GLFW_KEY_F11)
        bind(KeyCode.KEY_F12, GLFW.GLFW_KEY_F12)
        bind(KeyCode.KEY_F13, GLFW.GLFW_KEY_F13)
        bind(KeyCode.KEY_F14, GLFW.GLFW_KEY_F14)
        bind(KeyCode.KEY_F15, GLFW.GLFW_KEY_F15)
        bind(KeyCode.KEY_F16, GLFW.GLFW_KEY_F16)
        bind(KeyCode.KEY_F17, GLFW.GLFW_KEY_F17)
        bind(KeyCode.KEY_F18, GLFW.GLFW_KEY_F18)
        bind(KeyCode.KEY_F19, GLFW.GLFW_KEY_F19)
        bind(KeyCode.KEY_DELETE, GLFW.GLFW_KEY_DELETE, KeySymbol.DELETE)
        bind(KeyCode.KEY_HOME, GLFW.GLFW_KEY_HOME, KeySymbol.HOME)
        bind(KeyCode.KEY_END, GLFW.GLFW_KEY_END, KeySymbol.END)
        bind(KeyCode.KEY_INSERT, GLFW.GLFW_KEY_INSERT)
        bind(KeyCode.KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_UP)
        bind(KeyCode.KEY_PAGE_DOWN, GLFW.GLFW_KEY_PAGE_DOWN)
        bind(KeyCode.KEY_PRINT_SCREEN, GLFW.GLFW_KEY_PRINT_SCREEN)
        bind(KeyCode.KEY_PAUSE, GLFW.GLFW_KEY_PAUSE)
        bind(KeyCode.KEY_NUMPAD_ENTER, GLFW.GLFW_KEY_KP_ENTER, KeySymbol.ENTER)
        bind(KeyCode.KEY_NUMPAD_EQUAL, GLFW.GLFW_KEY_KP_EQUAL)
        bind(KeyCode.KEY_WORLD_1, GLFW.GLFW_KEY_WORLD_1)
        bind(KeyCode.KEY_WORLD_2, GLFW.GLFW_KEY_WORLD_2)
        bind(KeyCode.KEY_F20, GLFW.GLFW_KEY_F20)
        bind(KeyCode.KEY_F21, GLFW.GLFW_KEY_F21)
        bind(KeyCode.KEY_F22, GLFW.GLFW_KEY_F22)
        bind(KeyCode.KEY_F23, GLFW.GLFW_KEY_F23)
        bind(KeyCode.KEY_F24, GLFW.GLFW_KEY_F24)
        bind(KeyCode.KEY_F25, GLFW.GLFW_KEY_F25)
        bind(KeyCode.MOUSE_6, GLFW.GLFW_MOUSE_BUTTON_6)
        bind(KeyCode.MOUSE_7, GLFW.GLFW_MOUSE_BUTTON_7)
        bind(KeyCode.MOUSE_8, GLFW.GLFW_MOUSE_BUTTON_8)
    }

    private fun bind(code: KeyCode, token: Int, symbol: KeySymbol = KeySymbol.UNKNOWN) {
        val table = if (code.keyType == KeyType.KEY) keys else buttons
        check(table[token] == KeyCode.UNKNOWN)
        table[token] = code
        if (code.keyType == KeyType.KEY) symbols[token] = symbol
        tokens[code.ordinal] = token
    }

    fun key(token: Int): KeyCode = keys.getOrNull(token) ?: KeyCode.UNKNOWN

    fun button(token: Int): KeyCode = buttons.getOrNull(token) ?: KeyCode.UNKNOWN

    fun token(code: KeyCode): Int = tokens[code.ordinal]

    /**
     * Printable shortcuts follow the current layout. Unnamed keys use the token table.
     */
    fun symbol(token: Int, name: String?): KeySymbol {
        if (name != null) return printable(name)

        return symbols.getOrNull(token) ?: KeySymbol.UNKNOWN
    }

    private fun printable(name: String): KeySymbol = when (name.singleOrNull()?.uppercaseChar()) {
        'A' -> KeySymbol.A
        'C' -> KeySymbol.C
        'V' -> KeySymbol.V
        'X' -> KeySymbol.X
        'Y' -> KeySymbol.Y
        'Z' -> KeySymbol.Z
        ' ' -> KeySymbol.SPACE
        else -> KeySymbol.UNKNOWN
    }
}
