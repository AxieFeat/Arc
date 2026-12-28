package arc.window.egl

import java.nio.file.Path

internal object EglNativeAccessDenied {

    @JvmStatic
    fun main(args: Array<String>) {
        val stub = Path.of(checkNotNull(System.getProperty("arc.egl.test.stub")))
        val failure = runCatching { EglNativeBinding.open(stub).use {} }.exceptionOrNull()
        check(failure is IllegalStateException && failure.message.orEmpty().contains("--enable-native-access=ALL-UNNAMED")) {
            "The bridge must reject native access before opening a library"
        }
    }
}
