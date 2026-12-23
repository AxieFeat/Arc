package arc.asset

/**
 * Source of named assets.
 */
fun interface AssetSource {

    /**
     * Read an asset by its relative path, using '/' as the separator.
     * Each path segment must be a name, without empty, '.' or '..' segments.
     *
     * @param path Path relative to the root of this source.
     *
     * @return Bytes owned by the caller.
     * @throws IllegalArgumentException If the path is invalid.
     * @throws kotlinx.io.IOException If the asset could not be read.
     */
    suspend fun read(path: String): ByteArray
}
