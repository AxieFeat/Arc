@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.asset

@Suppress("UnusedPrivateProperty") // The browser defines the typed array constructor.
internal external class Int8Array(buffer: JsAny) : JsAny {

    val length: Int
}
