@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.asset

internal external class AbortController : JsAny {

    fun abort()
}
