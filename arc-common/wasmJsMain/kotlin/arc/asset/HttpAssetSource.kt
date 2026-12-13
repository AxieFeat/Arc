@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.asset

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.io.IOException
import kotlin.js.Promise

/**
 * Source of assets served over HTTP, relative to the current page by default.
 */
class HttpAssetSource(baseUrl: String = "") : AssetSource {

    private val root = if (baseUrl.isEmpty()) "" else baseUrl.trimEnd('/') + "/"

    override suspend fun read(path: String): ByteArray {
        checkAssetPath(path)

        val controller = AbortController()
        val buffer = try {
            val response = fetchAsset(root, path, controller).await()
            if (!response.ok) throw IOException("HTTP ${response.status} for asset $path")

            response.arrayBuffer().await()
        } catch (error: CancellationException) {
            controller.abort()
            throw error
        } catch (error: IOException) {
            controller.abort()
            throw error
        } catch (error: Throwable) {
            throw IOException("Failed to fetch asset $path", error)
        }

        val bytes = Int8Array(buffer)
        return ByteArray(bytes.length) { byteAt(bytes, it) }
    }
}

private external class AbortController : JsAny {

    fun abort()
}

private external interface AssetResponse : JsAny {

    val ok: Boolean
    val status: Int

    fun arrayBuffer(): Promise<JsAny>
}

@Suppress("UnusedPrivateProperty")
private external class Int8Array(buffer: JsAny) : JsAny {

    val length: Int
}

@Suppress("UnusedParameter")
private fun byteAt(bytes: Int8Array, index: Int): Byte = js("bytes[index]")

@Suppress("UnusedParameter")
private fun fetchAsset(root: String, path: String, controller: AbortController): Promise<AssetResponse> = js("""{
    const url = new URL(root + path.split('/').map(encodeURIComponent).join('/'), globalThis.location?.href);
    if (url.protocol !== 'http:' && url.protocol !== 'https:') throw new Error('Expected HTTP or HTTPS');
    return fetch(url, { mode: 'cors', signal: controller.signal });
}""")
