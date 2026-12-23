package arc.asset

import kotlinx.io.files.FileNotFoundException

/**
 * Source of assets embedded in the application.
 */
class EmbeddedAssetSource(assets: Map<String, ByteArray>) : AssetSource {

    private val assets = assets.mapValues { it.value.copyOf() }

    override suspend fun read(path: String): ByteArray {
        checkAssetPath(path)

        return assets[path]?.copyOf() ?: throw FileNotFoundException(path)
    }
}
