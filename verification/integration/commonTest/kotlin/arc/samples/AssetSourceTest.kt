package arc.samples

import arc.asset.EmbeddedAssetSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith

class AssetSourceTest {

    @Test
    fun ownsEmbeddedBytes() = runTest {
        val original = byteArrayOf(1, 2)
        val source = EmbeddedAssetSource(mapOf("images/control" to original))
        original.fill(0)

        val bytes = source.read("images/control")
        assertContentEquals(byteArrayOf(1, 2), bytes)
        bytes.fill(0)
        assertContentEquals(byteArrayOf(1, 2), source.read("images/control"))
    }

    @Test
    fun rejectsMissingAndInvalidPaths() = runTest {
        val source = EmbeddedAssetSource(emptyMap())
        assertFailsWith<FileNotFoundException> { source.read("images/missing") }

        for (path in listOf("", "/file", "dir/../file", "dir\\file", "file:///asset")) {
            assertFailsWith<IllegalArgumentException> { source.read(path) }
        }
    }

    @Test
    fun checksCancellationBeforeLookup() = runTest {
        val source = EmbeddedAssetSource(emptyMap())
        launch {
            cancel()
            assertFailsWith<CancellationException> { source.read("images/missing") }
        }.join()
    }
}
