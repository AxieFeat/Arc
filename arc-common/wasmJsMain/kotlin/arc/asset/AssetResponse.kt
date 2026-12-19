@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.asset

import kotlin.js.Promise

internal external interface AssetResponse : JsAny {

    val ok: Boolean
    val status: Int

    fun arrayBuffer(): Promise<JsAny>
}
