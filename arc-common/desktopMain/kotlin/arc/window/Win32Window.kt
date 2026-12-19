package arc.window

/**
 * A borrowed HWND, valid until the window closes.
 */
interface Win32Window : Window {

    val hwnd: Long
}
