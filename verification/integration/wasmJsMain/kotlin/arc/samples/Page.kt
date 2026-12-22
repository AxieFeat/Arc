@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.samples

import kotlin.js.Promise

internal external interface Page : JsAny {

    val sample: String
    val backend: String
    val compute: Boolean
    val canvas: JsAny
    val image: JsAny

    fun load(): Promise<JsAny>
    fun replace()
    fun status(text: String)
    fun close()
}
