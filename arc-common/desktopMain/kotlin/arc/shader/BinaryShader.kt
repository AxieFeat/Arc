package arc.shader

/**
 * Optional binary path. The source pair remains available for legacy drivers and editing.
 */
interface BinaryShader {

    fun load(vertexCode: ByteArray, fragmentCode: ByteArray, pushLimit: Int)
}
