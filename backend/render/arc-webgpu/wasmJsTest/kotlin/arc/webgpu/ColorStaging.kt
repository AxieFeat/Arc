@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

/** Count exact-sized JS color staging arrays during one browser upload, then restore the native constructor. */
internal external interface ColorStaging : JsAny {

    val arrays: Int

    fun close()
}

@Suppress("UnusedParameter") // The proxy returns genuine typed arrays, including for the native GPUQueue upload.
internal fun colorStaging(words: Int): ColorStaging = js("""{
    const native = globalThis.Uint32Array;
    let arrays = 0;
    const counted = new Proxy(native, {construct(target, args, identity) {
        if (args.length === 1 && args[0] === words) ++arrays;
        return Reflect.construct(target, args, identity);
    }});
    globalThis.Uint32Array = counted;
    return {get arrays() { return arrays; }, close() { if (globalThis.Uint32Array === counted) globalThis.Uint32Array = native; }};
}""")
