@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.samples

internal external interface MockRequests : JsAny {

    val aborted: Boolean

    fun restore()
}
