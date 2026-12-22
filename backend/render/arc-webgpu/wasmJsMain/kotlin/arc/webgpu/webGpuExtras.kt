@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.BrowserRenderer
import arc.graphics.CanvasCommands
import arc.graphics.CanvasProgram
import arc.graphics.CanvasRenderer
import arc.graphics.toJsFloats
import kotlinx.coroutines.await
import kotlin.js.Promise

private val runtime = nativeRuntime(canvasBindings(), webGpuDeviceOwner(), webGpuFrames(), webGpuScenePages(), webGpuSceneLookup())

@Suppress("UnusedParameter") // Keep private native helpers together at the asynchronous setup boundary.
private fun nativeRuntime(bindings: CanvasBindings, own: JsAny, frames: JsAny, pages: JsAny, lookup: JsAny): JsAny =
    js("({bindings,own,frames,pages,lookup})")

/**
 * Device selection is asynchronous. Cancellation also retires a late device.
 * Replacing a renderer on the same canvas transfers presentation ownership: closing the old renderer
 * releases its own device without unconfiguring the replacement.
 *
 * @param canvas Browser canvas that owns the drawing surface.
 * @param program Shader program for the canvas renderer.
 * @param lost Handler receiving the device loss reason.
 *
 * @return Renderer bound to the WebGPU canvas.
 */
suspend fun webGPU(canvas: JsAny, program: CanvasProgram, lost: (String) -> Unit): CanvasRenderer =
    createRenderer(canvas, program, lost, browserGpu())

private fun browserGpu(): JsAny = js("""({
    gpu:globalThis.navigator?.gpu, buffers:globalThis.GPUBufferUsage, textures:globalThis.GPUTextureUsage, stages:globalThis.GPUShaderStage
})""")

internal suspend fun createRenderer(canvas: JsAny, program: CanvasProgram, lost: (String) -> Unit, platform: JsAny): CanvasRenderer {
    val request = DeviceRequest()
    val colors = if (program.compute.isNullOrEmpty()) program.packedColors() else null
    val streams = vertexStreams(program.vertices.toJsFloats(), colors, program.instanceCount)
    val shaders = sources(program.vertex, program.fragment, program.compute)
    val result = create(canvas, request, shaders, streams, program.image, lost, platform, runtime)
    return try {
        BrowserRenderer("WebGPU", result.await(), program)
    } catch (failure: Throwable) {
        request.abort()
        throw failure
    }
}

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun sources(vertex: String, fragment: String, compute: String?): JsAny = js("({vertex, fragment, compute})")

@Suppress("UnusedParameter") // Generated colors have a count but no CPU staging array.
private fun vertexStreams(vertices: JsAny, colors: JsAny?, instanceCount: Int): JsAny = js("({vertices, colors, instanceCount})")

@Suppress("UnusedParameter", "LongParameterList", "LongMethod") // JavaScript reads the parameters by name inside the js expression.
private fun create(
    canvas: JsAny,
    request: DeviceRequest,
    sources: JsAny,
    streams: JsAny,
    image: JsAny,
    lost: (String) -> Unit,
    platform: JsAny,
    runtime: JsAny
): Promise<CanvasCommands> = js("""{
    return (async () => {
        const {gpu, buffers:GPUBufferUsage, textures:GPUTextureUsage, stages} = platform;
        const {bindings, own, frames, pages, lookup} = runtime;
        if (!gpu) throw Error('WebGPU unavailable');
        const adapter = await gpu.requestAdapter();
        if (!adapter) throw Error('WebGPU adapter unavailable');
        request.signal.throwIfAborted();
        const device = await adapter.requestDevice();
        const owner = own(device, request, bindings, lost);
        try {
            request.signal.throwIfAborted();
            // WebGPU copies HTML media from its intrinsic source, not its CSS/attribute layout box.
            const extent = 'naturalWidth' in image ? [image.naturalWidth, image.naturalHeight]
                : 'videoWidth' in image ? [image.videoWidth, image.videoHeight]
                : 'displayWidth' in image ? [image.displayWidth, image.displayHeight] : [image.width, image.height];
            if (extent.some(value => !Number.isInteger(value) || value < 1 || value > device.limits.maxTextureDimension2D)) {
                throw Error('Image dimensions are outside the WebGPU texture limits');
            }
            const {vertices, colors, instanceCount} = streams;
            // Keep byte arithmetic in JS Number: a valid Kotlin Int count can exceed a signed 32-bit byte size.
            const colorBytes = instanceCount * 4, workgroups = Math.ceil(instanceCount / 64);
            const {maxBufferSize, maxStorageBufferBindingSize, maxComputeWorkgroupsPerDimension} = device.limits;
            if (vertices.byteLength > maxBufferSize || colorBytes > maxBufferSize) throw Error('Vertex streams exceed the WebGPU buffer limit');
            if (sources.compute && colorBytes > maxStorageBufferBindingSize) throw Error('Instance colors exceed the WebGPU storage binding limit');
            if (sources.compute && workgroups > maxComputeWorkgroupsPerDimension) throw Error('Instance colors exceed the WebGPU dispatch limit');
            device.pushErrorScope('validation');
            const queue = device.queue;
            const format = gpu.getPreferredCanvasFormat();
            const upload = (values, usage) => {
                const b = device.createBuffer({size:values.byteLength, usage:usage | GPUBufferUsage.COPY_DST});
                queue.writeBuffer(b, 0, values);
                return b;
            };
            const points = upload(vertices, GPUBufferUsage.VERTEX);
            const instances = sources.compute
                ? device.createBuffer({size:colorBytes, usage:GPUBufferUsage.VERTEX | GPUBufferUsage.STORAGE})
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
                pass.dispatchWorkgroups(workgroups);
                pass.end();
                queue.submit([commands.finish()]);
            }

            const texture = device.createTexture({
                size:extent, format:'rgba8unorm',
                usage:GPUTextureUsage.COPY_DST | GPUTextureUsage.TEXTURE_BINDING | GPUTextureUsage.RENDER_ATTACHMENT
            });
            queue.copyExternalImageToTexture({source:image}, {texture}, extent);
            const view = texture.createView(), sampler = device.createSampler();
            const sceneLayout = pages.layout(device, stages);
            const pipeline = await device.createRenderPipelineAsync({
                layout:device.createPipelineLayout({bindGroupLayouts:[sceneLayout]}),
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
            const context = owner.configure(canvas, format);
            const storage = pages.storage(device, sceneLayout, view, sampler, GPUBufferUsage);
            return frames(device, context, pipeline, points, instances, owner, storage, lookup());
        } catch (failure) {
            owner.close();
            throw failure;
        }
    })();
}""")
