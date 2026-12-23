@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

@JsName("AbortController")
internal external class DeviceRequest : JsAny {

    fun abort()
}
