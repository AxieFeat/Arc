package arc.d3d

import java.nio.file.Files

/** The cache belongs to the same class loader that calls System.load, not process-global state. */
internal object D3dLibraries {

    private val cache = D3dLibraryCache(::loadBridge)

    fun load(id: String) {
        cache.load(id)
    }

    private fun loadBridge(id: String) {
        val os = System.getProperty("os.name")
        val arch = System.getProperty("os.arch")
        check(os.startsWith("Windows") && arch in setOf("amd64", "x86_64")) { "$id requires Windows x64, found $os $arch" }
        val file = Files.createTempFile("arc-$id-", ".dll")
        file.toFile().deleteOnExit()
        try {
            val input = checkNotNull(javaClass.getResourceAsStream("/windows-x64/arc-$id.dll")) {
                "Missing Windows x64 bridge for $id"
            }
            input.use { stream -> Files.newOutputStream(file).use { stream.copyTo(it) } }
            System.load(file.toAbsolutePath().toString())
        } catch (failure: Throwable) {
            // The file belongs to this failed attempt. Keep the original loader error even if Windows holds it open.
            runCatching { Files.deleteIfExists(file) }.onFailure(failure::addSuppressed)
            throw failure
        }
    }
}
