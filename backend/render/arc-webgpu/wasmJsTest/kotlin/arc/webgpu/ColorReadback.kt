@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import kotlin.js.Promise

/** A real WebGPU canvas with copy-source usage so the test can verify every rendered pixel. */
internal external interface ColorReadback : JsAny {

    val canvas: JsAny

    val image: JsAny

    val device: JsAny

    fun checkColors(): Promise<JsAny>
}

@Suppress("UnusedParameter") // The test surface wraps its own canvas, never global browser methods.
internal fun colorReadback(width: Int): ColorReadback = js("""{
    const output = document.createElement('canvas'), image = document.createElement('canvas');
    output.width = width; output.height = image.width = image.height = 1;
    const paint = image.getContext('2d'); paint.fillStyle = 'white'; paint.fillRect(0,0,1,1);
    const target = output.getContext('webgpu');
    if (!target) throw Error('A WebGPU browser is required for the instance pixel test');
    let device, format, texture;
    const context = {
        configure(options) {
            device = options.device; format = options.format;
            target.configure({...options, usage:GPUTextureUsage.RENDER_ATTACHMENT | GPUTextureUsage.COPY_SRC});
        },
        getCurrentTexture:() => texture = target.getCurrentTexture(),
        getConfiguration:() => target.getConfiguration?.(), unconfigure:() => target.unconfigure()
    };
    return {
        canvas:{getContext:() => context}, image, get device() {return device;},
        async checkColors() {
            const row = Math.ceil(width * 4 / 256) * 256;
            const staging = device.createBuffer({size:row, usage:GPUBufferUsage.COPY_DST | GPUBufferUsage.MAP_READ});
            try {
                const encoder = device.createCommandEncoder();
                encoder.copyTextureToBuffer({texture}, {buffer:staging, bytesPerRow:row}, [width,1]);
                device.queue.submit([encoder.finish()]);
                await staging.mapAsync(GPUMapMode.READ);
                const bytes = new Uint8Array(staging.getMappedRange());
                const red = format === 'bgra8unorm' ? 2 : 0;
                for (let x=0; x<width; ++x) {
                    const i = x*4, even = (x & 1) === 0;
                    if (bytes[i+red] !== (even ? 255 : 0) || bytes[i+1] !== (even ? 0 : 255) || bytes[i+2-red] !== 0 || bytes[i+3] !== 255) {
                        throw Error('Incorrect instance color at pixel ' + x + ': ' + bytes.slice(i,i+4));
                    }
                }
                return true;
            } finally { staging.destroy(); }
        }
    };
}""")
