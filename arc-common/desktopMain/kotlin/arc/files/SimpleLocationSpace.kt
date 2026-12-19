package arc.files

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import java.net.URL
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.ConcurrentHashMap

internal object SimpleLocationSpace : LocationSpace {

    private val extracted = ConcurrentHashMap<String, Path>()

    override val applicationDirectory: Path = run {
        val file = Path(Paths.get(
            SimpleLocationSpace::class.java.protectionDomain.codeSource.location.toURI()
        ).parent.toString())

        if (!SystemFileSystem.exists(file)) {
            SystemFileSystem.createDirectories(file)
        }

        return@run file
    }

    override fun file(loc: FileLocation, path: String): Path {
        return when (loc) {
            FileLocation.CLASSPATH -> classpath(path)
            FileLocation.ABSOLUTE -> absolute(path)
            FileLocation.LOCAL -> local(path)
        }
    }

    override fun classpath(path: String): Path {
        val loader = Thread.currentThread().contextClassLoader ?: javaClass.classLoader
        val resource = requireNotNull(loader.getResource(path.removePrefix("/"))) { "Missing classpath resource '$path'" }

        return when (resource.protocol) {
            "file" -> Path(Paths.get(resource.toURI()).toString())
            "jar" -> extracted.computeIfAbsent(resource.toExternalForm()) { extract(resource) }
            else -> error("Unsupported resource protocol '${resource.protocol}'")
        }
    }

    override fun absolute(path: String): Path {
        return Path(path)
    }

    override fun local(path: String): Path {
        return Path(applicationDirectory, path)
    }

    // SystemFileSystem cannot read a ZIP entry by its path. Keep one stable file per archive URL.
    private fun extract(resource: URL): Path {
        val connection = resource.openConnection()
        connection.useCaches = false

        val target = Files.createTempFile("arc-resource-", ".bin")
        target.toFile().deleteOnExit()
        connection.getInputStream().use { input ->
            Files.newOutputStream(target).use { output -> input.copyTo(output) }
        }

        return Path(target.toString())
    }
}
