package arc.asset

internal open class SimpleAssetStack<T : AssetLike>(
    protected val entries: MutableSet<T>
) : AssetStack<T> {

    override val assets: Set<T> = ReadOnlySet(entries)

    override fun iterator() = assets.iterator()

    override fun equals(other: Any?) = other is SimpleAssetStack<*> && assets == other.assets

    override fun hashCode() = assets.hashCode()

    private class ReadOnlySet<T>(private val entries: Set<T>) : AbstractSet<T>() {

        override val size get() = entries.size

        override fun contains(element: T) = entries.contains(element)

        override fun iterator(): Iterator<T> {
            val source = entries.iterator()
            return object : Iterator<T> {

                override fun hasNext() = source.hasNext()

                override fun next(): T {
                    if (!source.hasNext()) throw NoSuchElementException()

                    return source.next()
                }
            }
        }
    }

    private class Mutable<T : AssetLike>(entries: MutableSet<T>) : SimpleAssetStack<T>(entries), MutableAssetStack<T> {

        override fun add(asset: T) {
            entries.add(asset)
        }

        override fun remove(asset: T) {
            entries.remove(asset)
        }
    }

    object Factory : AssetStack.Factory {

        override fun <T : AssetLike> create(assets: Set<T>): AssetStack<T> {
            return SimpleAssetStack(assets.toMutableSet())
        }
    }

    object MutableFactory : MutableAssetStack.Factory {

        override fun <T : AssetLike> create(assets: Set<T>): MutableAssetStack<T> {
            return Mutable(assets.toMutableSet())
        }
    }
}
