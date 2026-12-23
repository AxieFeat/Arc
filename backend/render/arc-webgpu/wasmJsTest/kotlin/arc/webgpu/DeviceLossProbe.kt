@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import kotlin.js.Promise

/** Observe an actual GPUDevice.lost signal; record post-loss work without forwarding it to an unavailable device. */
internal external interface DeviceLossProbe : JsAny {

    val nativeCalls: Int

    fun destroy(): Promise<JsAny>
}

@Suppress("UnusedParameter") // All overrides are scoped to this test's device and its one open pass.
internal fun deviceLossProbe(device: JsAny): DeviceLossProbe = js("""{
    const create = device.createCommandEncoder;
    let pass, calls = 0;
    device.createCommandEncoder = function(...args) {
        const encoder = create.apply(this,args), begin = encoder.beginRenderPass;
        encoder.beginRenderPass = function(...options) {return pass = begin.apply(this,options);};
        return encoder;
    };
    const guard = () => { ++calls; throw Error('Attempted native work after device loss'); };
    return {
        get nativeCalls() { return calls; },
        async destroy() {
            const lost = device.lost;
            device.createCommandEncoder = device.createBuffer = guard;
            device.queue.writeBuffer = device.queue.submit = guard;
            pass.setBindGroup = pass.draw = pass.end = guard;
            device.destroy();
            const info = await lost;
            if (info.reason !== 'destroyed') throw Error('Unexpected loss reason: ' + info.reason);
            return true;
        }
    };
}""")
