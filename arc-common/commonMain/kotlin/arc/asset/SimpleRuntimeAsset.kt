package arc.asset

internal class SimpleRuntimeAsset(
    bytes: ByteArray
) : AbstractStringAsset(), RuntimeAsset {

    private val content = bytes.copyOf()
    private val contentHash by lazy { content.contentHashCode() }

    override val bytes: ByteArray
        get() = content.copyOf()

    override val text: String by lazy { content.decodeToString() }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SimpleRuntimeAsset) return false

        return content.contentEquals(other.content)
    }

    override fun hashCode(): Int {
        return contentHash
    }

    object Factory : RuntimeAsset.Factory {

        override fun create(bytes: ByteArray): RuntimeAsset {
            return SimpleRuntimeAsset(bytes)
        }
    }
}
