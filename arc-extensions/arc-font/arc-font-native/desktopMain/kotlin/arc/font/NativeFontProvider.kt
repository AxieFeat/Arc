package arc.font

import org.lwjgl.util.freetype.FreeType

/**
 * Explicit native font factory. The resulting provider belongs to the creating thread.
 */
object NativeFontProvider {

    fun of(): FontProvider = FreeTypeFontProvider()
}

internal fun checkFreeType(code: Int, operation: String) {
    check(code == 0) { "Failed to $operation (FreeType error 0x${code.toString(16)})" }
}
