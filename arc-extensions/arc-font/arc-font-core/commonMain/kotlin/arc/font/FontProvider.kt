package arc.font

import arc.util.pattern.Cleanable

/**
 * Explicitly created service. cleanup releases all loaded faces; it is idempotent.
 */
interface FontProvider : Cleanable {

    /**
     * Change [version] when replacing the bytes under a stable [id]; live duplicate IDs are rejected.
     *
     * @param id Identifier to resolve.
     * @param data Encoded font file.
     * @param faceIndex Index of the face in the font collection.
     * @param version Version used to invalidate cached font data.
     *
     * @return Font face loaded from the supplied data.
     */
    fun load(id: String, data: ByteArray, faceIndex: Int = 0, version: Long = 0): FontFace
}
