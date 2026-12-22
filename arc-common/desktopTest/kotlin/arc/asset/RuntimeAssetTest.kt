package arc.asset

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuntimeAssetTest {

    @Test
    fun callerMutationKeepsSnapshot() {
        val original = "hello"
        val input = original.encodeToByteArray()
        val asset = SimpleRuntimeAsset.Factory.create(input)
        val peer = SimpleRuntimeAsset.Factory.create(input.copyOf())
        val assets = hashSetOf(asset)
        val originalHash = asset.hashCode()

        input[0] = 0
        asset.bytes[1] = 0

        assertContentEquals(original.encodeToByteArray(), asset.bytes)
        assertEquals(original, asset.text)
        assertEquals(peer, asset)
        assertEquals(originalHash, asset.hashCode())
        assertTrue(peer in assets)
        assertEquals('h', asset[0])
        assertEquals("ell", asset.subSequence(1, 4))
    }

    @Test
    fun binaryAssetsPreserveExactBytes() {
        val input = byteArrayOf(0, -1, 42, -128)
        val asset = SimpleRuntimeAsset.Factory.create(input)
        assertContentEquals(input, asset.bytes)
        assertEquals(input.decodeToString(), asset.text)
        assertEquals(asset, SimpleRuntimeAsset.Factory.create(input.copyOf()))
        assertEquals(0, SimpleRuntimeAsset.Factory.create(byteArrayOf()).length)
    }
}
