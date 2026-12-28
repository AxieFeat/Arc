package arc.window.egl

import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

internal object EglNativeLibrary {

    private const val PATH_PROPERTY = "arc.egl.bridge.path"
    private const val MAC_RESOURCE = "/macos-universal/libArcEGLBridge.dylib"

    fun openMac(): EglNativeBinding {
        requireMacArchitecture(System.getProperty("os.arch"))
        val overridePath = System.getProperty(PATH_PROPERTY)
        if (overridePath != null) {
            require(overridePath.isNotBlank()) { "$PATH_PROPERTY must point to an absolute native library path" }
            return EglNativeBinding.open(Path.of(overridePath))
        }

        val input = checkNotNull(javaClass.getResourceAsStream(MAC_RESOURCE)) {
            "Missing packaged Arc EGL bridge for macOS; use a complete Arc desktop publication or $PATH_PROPERTY"
        }
        return openResource(input)
    }

    fun requireMacArchitecture(architecture: String) {
        check(architecture in setOf("aarch64", "arm64", "amd64", "x86_64")) {
            "Unsupported macOS EGL bridge architecture: $architecture"
        }
    }

    fun openResource(input: InputStream): EglNativeBinding {
        var extracted: Path? = null
        try {
            input.use { stream ->
                val file = Files.createTempFile("arc-egl-bridge-", ".dylib").toAbsolutePath()
                extracted = file
                Files.copy(stream, file, StandardCopyOption.REPLACE_EXISTING)
            }
            val file = checkNotNull(extracted)

            // The extracted file is retained for the process lifetime.
            file.toFile().deleteOnExit()
            return EglNativeBinding.open(file)
        } catch (failure: Throwable) {
            extracted?.let { removeFailedExtraction(it, failure) }
            throw failure
        }
    }

    private fun removeFailedExtraction(path: Path, failure: Throwable) {
        try {
            Files.deleteIfExists(path)
        } catch (closing: Throwable) {
            failure.addSuppressed(closing)
        }
    }
}
