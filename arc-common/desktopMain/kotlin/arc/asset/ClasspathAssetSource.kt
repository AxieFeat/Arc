package arc.asset

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.io.files.FileNotFoundException

/**
 * Source of assets packaged on the application classpath.
 */
class ClasspathAssetSource(
    private val classLoader: ClassLoader = Thread.currentThread().contextClassLoader
        ?: ClasspathAssetSource::class.java.classLoader
) : AssetSource {

    override suspend fun read(path: String): ByteArray {
        checkAssetPath(path)

        return runInterruptible(Dispatchers.IO) {
            val stream = classLoader.getResourceAsStream(path) ?: throw FileNotFoundException(path)
            stream.use { it.readBytes() }
        }
    }
}
