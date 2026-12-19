@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.BrowserRenderer
import arc.graphics.CanvasCommands
import arc.graphics.CanvasProgram
import arc.graphics.CanvasRenderer
import arc.graphics.toJsFloats
import kotlinx.coroutines.await
import kotlin.js.Promise

/**
 * Device selection is asynchronous. Cancellation also retires a late device.
 *
 * @param canvas Browser canvas that owns the drawing surface.
 * @param program Shader program for the canvas renderer.
 * @param lost Handler receiving the device loss reason.
 *
 * @return Renderer bound to the WebGPU canvas.
 */
suspend fun webGPU(canvas: JsAny, program: CanvasProgram, lost: (String) -> Unit): CanvasRenderer {
    val request = DeviceRequest()
    val data = program.vertices.toJsFloats()
    val colors = program.packedColors()
    val shaders = sources(program.vertex, program.fragment, program.compute)
    val result = create(canvas, request, shaders, data, colors, program.image, lost)
    return try {
        BrowserRenderer("WebGPU", result.await(), program)
    } catch (failure: Throwable) {
        request.abort()
        throw failure
    }
}

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun sources(vertex: String, fragment: String, compute: String?): JsAny = js("({vertex, fragment, compute})")

@Suppress("UnusedParameter", "LongParameterList", "LongMethod") // JavaScript reads the parameters by name inside the js expression.
private fun create(
    canvas: JsAny,
    request: DeviceRequest,
    sources: JsAny,
    vertices: JsAny,
    colors: JsAny,
    image: JsAny,
    lost: (String) -> Unit
): Promise<CanvasCommands> = js("""{
    return (async () => {
        if (!navigator.gpu) throw Error('WebGPU unavailable');
        const adapter = await navigator.gpu.requestAdapter();
        if (!adapter) throw Error('WebGPU adapter unavailable');
        request.signal.throwIfAborted();
        const device = await adapter.requestDevice();
        let context = null, active = true;
        const close = () => {
            if (!active) return;
            active = false;
            if (context) context.unconfigure();
            device.destroy();
        };
        request.signal.addEventListener('abort', close, {once:true});
        try {
            request.signal.throwIfAborted();
            device.lost.then(info => { if (active) lost(info.message || 'WebGPU device lost'); });
            device.addEventListener('uncapturederror', e => { if (active) lost(e.error.message); });
            device.pushErrorScope('validation');
            const queue = device.queue;
            const format = navigator.gpu.getPreferredCanvasFormat();
            const upload = (values, usage) => {
                const b = device.createBuffer({size:values.byteLength, usage:usage | GPUBufferUsage.COPY_DST});
                queue.writeBuffer(b, 0, values);
                return b;
            };
            const points = upload(vertices, GPUBufferUsage.VERTEX);
            const instances = sources.compute
                ? device.createBuffer({size:colors.byteLength, usage:GPUBufferUsage.VERTEX | GPUBufferUsage.STORAGE})
                : upload(colors, GPUBufferUsage.VERTEX);
            if (sources.compute) {
                const kernel = await device.createComputePipelineAsync({
                    layout:'auto', compute:{module:device.createShaderModule({code:sources.compute}), entryPoint:'main'}
                });
                const group = device.createBindGroup({layout:kernel.getBindGroupLayout(0),
                    entries:[{binding:0,resource:{buffer:instances}}]});
                const commands = device.createCommandEncoder();
                const pass = commands.beginComputePass();
                pass.setPipeline(kernel);
                pass.setBindGroup(0, group);
                pass.dispatchWorkgroups(Math.ceil(colors.length / 64));
                pass.end();
                queue.submit([commands.finish()]);
            }

            const texture = device.createTexture({
                size:[image.width,image.height], format:'rgba8unorm',
                usage:GPUTextureUsage.COPY_DST | GPUTextureUsage.TEXTURE_BINDING | GPUTextureUsage.RENDER_ATTACHMENT
            });
            queue.copyExternalImageToTexture({source:image}, {texture}, [image.width,image.height]);
            const view = texture.createView(), sampler = device.createSampler();
            const pipeline = await device.createRenderPipelineAsync({
                layout:'auto',
                vertex:{
                    module:device.createShaderModule({code:sources.vertex}), entryPoint:'main',
                    buffers:[
                        {arrayStride:16,attributes:[{shaderLocation:0,format:'float32x4',offset:0}]},
                        {arrayStride:4,stepMode:'instance',attributes:[{shaderLocation:1,format:'unorm8x4',offset:0}]}
                    ]
                },
                fragment:{module:device.createShaderModule({code:sources.fragment}), entryPoint:'main',targets:[{format}]}
            });
            const failure = await device.popErrorScope();
            if (failure) throw Error(failure.message);
            request.signal.throwIfAborted();
            context = canvas.getContext('webgpu');
            if (!context) throw Error('WebGPU canvas unavailable');
            context.configure({device, format, alphaMode:'opaque'});

            // Separate constants for all draws encoded before the same submission.
            const slots = [], values = new Float32Array(4);
            let encoder, pass, index;
            return {
                begin() {
                    encoder = device.createCommandEncoder();
                    pass = encoder.beginRenderPass({colorAttachments:[{
                        view:context.getCurrentTexture().createView(),
                        clearValue:[0.23,0.32,0.24,1],loadOp:'clear',storeOp:'store'
                    }]});
                    pass.setPipeline(pipeline);
                    pass.setVertexBuffer(0, points);
                    pass.setVertexBuffer(1, instances);
                    index = 0;
                },
                draw(first, count, n, x, y, z, w) {
                    if (index === slots.length) {
                        const buffer = device.createBuffer({size:16,usage:GPUBufferUsage.UNIFORM | GPUBufferUsage.COPY_DST});
                        const group = device.createBindGroup({layout:pipeline.getBindGroupLayout(0), entries:[
                            {binding:0,resource:{buffer}},{binding:1,resource:view},{binding:2,resource:sampler}
                        ]});
                        slots.push({buffer,group});
                    }
                    const slot = slots[index++];
                    values[0] = x; values[1] = y; values[2] = z; values[3] = w;
                    queue.writeBuffer(slot.buffer, 0, values);
                    pass.setBindGroup(0, slot.group);
                    pass.draw(count, n, first);
                },
                end() { pass.end(); queue.submit([encoder.finish()]); },
                close
            };
        } catch (failure) {
            close();
            throw failure;
        }
    })();
}""")
