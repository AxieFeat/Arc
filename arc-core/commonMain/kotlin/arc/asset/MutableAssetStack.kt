package arc.asset

import kotlin.jvm.JvmStatic
import arc.Arc.single
import arc.annotations.TypeFactory
import arc.annotations.InternalApi

/**
 * Represents a mutable stack of assets.
 *
 * @param T The type of asset contained in the stack, which must implement the [AssetLike] interface.
 */
interface MutableAssetStack<T : AssetLike> : AssetStack<T> {

    /**
     * Add new asset to the stack.
     *
     * @param asset Asset to add.
     */
    fun add(asset: T)

    /**
     * Remove asset from the stack.
     *
     * @param asset Asset to remove.
     */
    fun remove(asset: T)

    @InternalApi
    @TypeFactory
    interface Factory {

        fun <T : AssetLike> create(assets: Set<T>): MutableAssetStack<T>
    }

    companion object {

        /**
         * Create a new stack of assets.
         *
         * @param T Type of asset.
         * @param assets Assets of stack, copied before returning.
         *
         * @return New instance of [MutableAssetStack].
         */
        @JvmStatic
        fun <T : AssetLike> of(assets: Set<T> = setOf()): MutableAssetStack<T> {
            return single<Factory>().create(assets)
        }

        /**
         * Create a new stack of assets.
         *
         * @param T Type of asset.
         * @param asset Assets of stack.
         *
         * @return New instance of [MutableAssetStack].
         */
        @JvmStatic
        fun <T : AssetLike> of(vararg asset: T): MutableAssetStack<T> = of(asset.toSet())

        /**
         * Create a new stack of assets without elements.
         *
         * @return New instance of [MutableAssetStack].
         */
        @JvmStatic
        fun empty(): MutableAssetStack<Nothing> {
            return of(emptySet())
        }
    }
}
