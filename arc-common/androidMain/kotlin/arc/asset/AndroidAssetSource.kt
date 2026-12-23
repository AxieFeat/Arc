package arc.asset

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/**
 * Source of assets packaged in the Android assets directory.
 */
class AndroidAssetSource(
    private val assets: AssetManager
) : AssetSource {

    override suspend fun read(path: String): ByteArray {
        checkAssetPath(path)

        return runInterruptible(Dispatchers.IO) {
            assets.open(path).use { it.readBytes() }
        }
    }
}
