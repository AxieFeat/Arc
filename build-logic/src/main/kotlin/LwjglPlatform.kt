package arc.build

/**
 * This enum represents the different LWJGL platforms and their corresponding classifiers.
 */
enum class LwjglPlatform(val classifier: String) {

    WINDOWS("natives-windows"),
    LINUX("natives-linux"),
    MACOS("natives-macos"),
    MACOS_ARM64("natives-macos-arm64")
}
