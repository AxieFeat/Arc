@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.samples

import arc.asset.HttpAssetSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HttpAssetSourceTest {

    @Test
    fun readsAndCancelsHttpAssets() = runTest {
        val source = HttpAssetSource("https://assets.invalid/images")
        val requests = mockFetch()
        try {
            assertContentEquals(byteArrayOf(0, -1), source.read("a#b.png"))

            val missing = assertFailsWith<IOException> { source.read("missing") }
            assertTrue("404" in missing.message.orEmpty())
            assertFailsWith<IOException> { source.read("blocked") }
            assertFailsWith<IOException> { source.read("offline") }

            val pending = launch(start = CoroutineStart.UNDISPATCHED) { source.read("pending") }
            pending.cancelAndJoin()
            assertTrue(requests.aborted)
        } finally {
            requests.restore()
        }
    }
}

private external interface MockRequests : JsAny {

    val aborted: Boolean

    fun restore()
}

private fun mockFetch(): MockRequests = js("""{
    const previous = globalThis.fetch;
    const requests = { aborted: false, restore: () => { globalThis.fetch = previous; } };
    globalThis.fetch = (url, options) => {
        if (url.origin !== 'https://assets.invalid' || options.mode !== 'cors') throw new Error('Unexpected request');
        switch (url.pathname) {
            case '/images/a%23b.png': return Promise.resolve(new Response(new Uint8Array([0, 255])));
            case '/images/missing': return Promise.resolve(new Response(null, { status: 404 }));
            case '/images/blocked': return Promise.reject(new TypeError('CORS policy'));
            case '/images/offline': return Promise.reject(new TypeError('Network error'));
            case '/images/pending': return new Promise((resolve, reject) => {
                options.signal.addEventListener('abort', () => {
                    requests.aborted = true;
                    reject(options.signal.reason);
                });
            });
            default: throw new Error('Unexpected asset');
        }
    };
    return requests;
}""")
