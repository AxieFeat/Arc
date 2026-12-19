package arc.window

import arc.input.KeyCode
import arc.input.KeyType

/**
 * Bidirectional mapping for window drivers with bounded physical key and button tokens.
 * Each adapter defines its own table and the value returned for unsupported bindings.
 */
abstract class WindowKeyMap(keyCount: Int, buttonCount: Int, private val unknown: Int) {

    private val keys = Array(keyCount) { KeyCode.UNKNOWN }
    private val buttons = Array(buttonCount) { KeyCode.UNKNOWN }
    private val symbols = Array(keyCount) { KeySymbol.UNKNOWN }
    private val tokens = IntArray(KeyCode.entries.size) { unknown }

    protected fun bind(code: KeyCode, token: Int) {
        val table = if (code.keyType == KeyType.KEY) keys else buttons
        check(token != unknown && table[token] == KeyCode.UNKNOWN && tokens[code.ordinal] == unknown)
        table[token] = code
        if (code.keyType == KeyType.KEY) symbols[token] = SYMBOLS[code] ?: KeySymbol.UNKNOWN
        tokens[code.ordinal] = token
    }

    fun key(token: Int): KeyCode = keys.getOrNull(token) ?: KeyCode.UNKNOWN

    fun button(token: Int): KeyCode = buttons.getOrNull(token) ?: KeyCode.UNKNOWN

    fun token(code: KeyCode): Int = tokens[code.ordinal]

    /**
     * Printable shortcuts follow the current layout. Unnamed keys use the token table.
     *
     * @param token Key identifier supplied by the window backend.
     * @param name Printable key name, if provided by the platform.
     *
     * @return Logical key symbol for the given platform input.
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

    companion object {

        private val SYMBOLS = mapOf(
            KeyCode.KEY_ESCAPE to KeySymbol.ESCAPE,
            KeyCode.KEY_BACKSPACE to KeySymbol.BACKSPACE,
            KeyCode.KEY_ENTER to KeySymbol.ENTER,
            KeyCode.KEY_TAB to KeySymbol.TAB,
            KeyCode.KEY_SPACE to KeySymbol.SPACE,
            KeyCode.KEY_LEFT to KeySymbol.LEFT,
            KeyCode.KEY_UP to KeySymbol.UP,
            KeyCode.KEY_RIGHT to KeySymbol.RIGHT,
            KeyCode.KEY_DOWN to KeySymbol.DOWN,
            KeyCode.KEY_A to KeySymbol.A,
            KeyCode.KEY_C to KeySymbol.C,
            KeyCode.KEY_V to KeySymbol.V,
            KeyCode.KEY_X to KeySymbol.X,
            KeyCode.KEY_Y to KeySymbol.Y,
            KeyCode.KEY_Z to KeySymbol.Z,
            KeyCode.KEY_DELETE to KeySymbol.DELETE,
            KeyCode.KEY_HOME to KeySymbol.HOME,
            KeyCode.KEY_END to KeySymbol.END,
            KeyCode.KEY_NUMPAD_ENTER to KeySymbol.ENTER
        )
    }
}
