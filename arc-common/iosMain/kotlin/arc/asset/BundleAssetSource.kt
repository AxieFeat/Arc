package arc.asset

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import platform.Foundation.NSBundle

/**
 * Source of assets packaged in an iOS bundle.
 */
class BundleAssetSource(
    private val bundle: NSBundle = NSBundle.mainBundle
) : AssetSource {

    override suspend fun read(path: String): ByteArray {
        checkAssetPath(path)

        return withContext(Dispatchers.IO) {
            val directory = path.substringBeforeLast('/', "").ifEmpty { null }
            val file = bundle.pathForResource(path.substringAfterLast('/'), null, directory)
                ?: throw FileNotFoundException(path)

            SystemFileSystem.source(Path(file)).buffered().use { it.readByteArray() }
        }
    }
}
