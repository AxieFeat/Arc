package arc.window.egl

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle
import java.nio.file.Files
import java.nio.file.Path

internal class EglNativeBinding private constructor(
    private val arena: Arena,
    private val word: EglNativeWord,
    private val handle: MethodHandle
) : AutoCloseable {

    fun getNativeLayer(windowPtr: Long): Long {
        // This is a window-creation call, not a render-loop invocation.
        return when (word) {
            EglNativeWord.WORD32 -> {
                val argument = EglNativeWord.narrow(windowPtr)
                EglNativeWord.widen(handle.invokeWithArguments(argument) as Int)
            }

            EglNativeWord.WORD64 -> {
                handle.invokeWithArguments(windowPtr) as Long
            }
        }
    }

    override fun close() {
        arena.close()
    }

    companion object {

        private const val SYMBOL = "arc_egl_get_native_layer_v1"

        fun open(path: Path): EglNativeBinding {
            require(path.isAbsolute) { "The native EGL bridge path must be absolute" }
            require(Files.isRegularFile(path)) { "The native EGL bridge is not a regular file: $path" }
            check(EglNativeBinding::class.java.module.isNativeAccessEnabled) {
                "Arc EGL bridge requires JVM native access for Arc (classpath: --enable-native-access=ALL-UNNAMED)"
            }

            val arena = Arena.ofShared()
            try {
                val lookup = SymbolLookup.libraryLookup(path, arena)
                val symbol = lookup.find(SYMBOL).orElseThrow {
                    UnsatisfiedLinkError("Native EGL bridge does not export $SYMBOL: $path")
                }
                val word = EglNativeWord.forPointerWidth(ValueLayout.ADDRESS.byteSize())
                val layout = when (word) {
                    EglNativeWord.WORD32 -> ValueLayout.JAVA_INT
                    EglNativeWord.WORD64 -> ValueLayout.JAVA_LONG
                }
                val descriptor = FunctionDescriptor.of(layout, layout)
                val handle = Linker.nativeLinker().downcallHandle(symbol, descriptor)
                return EglNativeBinding(arena, word, handle)
            } catch (failure: Throwable) {
                try {
                    arena.close()
                } catch (closing: Throwable) {
                    failure.addSuppressed(closing)
                }
                throw failure
            }
        }
    }
}
