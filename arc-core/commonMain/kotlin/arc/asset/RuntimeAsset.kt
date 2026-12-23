package arc.asset

import kotlin.jvm.JvmStatic
import arc.Arc.single
import arc.annotations.TypeFactory
import arc.annotations.InternalApi

/**
 * This interface represents some asset, that available only at runtime.
 *
 * The byte content is a snapshot of the factory input. Each [bytes] access returns a caller-owned copy.
 * [text] decodes the snapshot as UTF-8, replacing malformed sequences.
 */
interface RuntimeAsset : StringAsset {

    /** A caller-owned copy of this asset’s original byte content. */
    override val bytes: ByteArray

    @InternalApi
    @TypeFactory
    interface Factory {

        fun create(bytes: ByteArray): RuntimeAsset
    }

    companion object {

        /**
         * Create instance of [RuntimeAsset] from bytes.
         *
         * @param bytes Bytes of asset, copied before returning.
         *
         * @return New instance of [RuntimeAsset].
         */
        @JvmStatic
        fun from(bytes: ByteArray): RuntimeAsset {
            return single<Factory>().create(bytes)
        }

        /**
         * Create instance of [RuntimeAsset] from string.
         *
         * @param text String of asset (Will be serialized to bytes).
         *
         * @return New instance of [RuntimeAsset].
         */
        @JvmStatic
        fun from(text: String): RuntimeAsset = from(text.encodeToByteArray())
    }
}
