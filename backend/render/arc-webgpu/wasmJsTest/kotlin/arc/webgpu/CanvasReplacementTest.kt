@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

internal class CanvasReplacementTest {

    @Test
    fun closingPreviousRendererLeavesNewRendererDrawable() = runTest {
        val host = recordingHost()
        val program = CanvasProgram(FloatArray(4), intArrayOf(-1), host.image, "vertex", "fragment")
        val errors = mutableListOf<String>()
        val report: (String) -> Unit = { errors.add(it) }
        val previous = createRenderer(host.canvas, program, report, host.platform)
        try {
            val current = createRenderer(host.canvas, program, report, host.platform)
            try {
                // CanvasHost.replace(current) closes the previous renderer after construction of the new one.
                host.emitError(0, "old device")
                host.emitError(1, "current device")
                assertEquals(listOf("current device"), errors)
                previous.close()
                assertEquals(1, host.destroyed)
                assertEquals(0, host.unconfigured)
                current.begin()
                current.triangles(0, 1, 1, FloatArray(4))
                current.end()
                assertEquals(1, host.submitted)
            } finally {
                current.close()
            }
        } finally {
            previous.close()
        }
        assertEquals(2, host.destroyed)
        assertEquals(1, host.unconfigured)
    }

    @Test
    fun directHostReconfigurationInvalidatesOpenAndFutureFrames() = runTest {
        val host = recordingHost()
        val program = CanvasProgram(FloatArray(4), intArrayOf(-1), host.image, "vertex", "fragment")
        val renderer = createRenderer(host.canvas, program, ::error, host.platform)
        try {
            renderer.begin()
            host.replaceExternally()
            assertFails { renderer.end() }
            assertFails { renderer.begin() }
            host.emitError(0, "superseded device")
            assertEquals(0, host.submitted)
        } finally {
            renderer.close()
        }
        assertEquals(1, host.destroyed)
        assertEquals(0, host.unconfigured)
    }
}

private external interface RecordingHost : JsAny {

    val platform: JsAny

    val canvas: JsAny

    val image: JsAny

    val destroyed: Int

    val unconfigured: Int

    val submitted: Int

    fun emitError(index: Int, message: String)

    fun replaceExternally()
}

private fun recordingHost(): RecordingHost = js("""{
    let active, destroyed = 0, unconfigured = 0, submitted = 0;
    const context = {
        configure(options) { active = options.device; },
        getConfiguration() { return active ? {device:active} : null; },
        unconfigure() { active = null; ++unconfigured; },
        getCurrentTexture() {
            if (!active) throw Error('Canvas is not configured');
            return {createView:() => active};
        }
    };
    const listeners = [];
    const noop = () => {};
    const make = () => ({});
    const device = () => {
        const owner = {
            lost:new Promise(noop), destroy() { ++destroyed; },
            queue:{writeBuffer:noop, copyExternalImageToTexture:noop, submit() { ++submitted; }},
            addEventListener(name, callback) { if (name === 'uncapturederror') listeners.push(callback); },
            pushErrorScope:noop, popErrorScope:async () => null,
            createBuffer:make, createSampler:make, createShaderModule:make, createBindGroup:make,
            createTexture:() => ({createView:make}),
            createRenderPipelineAsync:async () => ({getBindGroupLayout:make}),
            createCommandEncoder:() => ({
                beginRenderPass(options) {
                    if (options.colorAttachments[0].view !== owner) throw Error('Wrong device for this canvas');
                    return {setPipeline:noop, setVertexBuffer:noop, setBindGroup:noop, draw:noop, end:noop};
                },
                finish:make
            })
        };
        return owner;
    };
    const gpu = {
        requestAdapter:async () => ({requestDevice:async () => device()}),
        getPreferredCanvasFormat:() => 'rgba8unorm'
    };
    return {
        canvas:{getContext:() => context}, image:{width:1,height:1},
        platform:{gpu, buffers:{COPY_DST:1,VERTEX:2,UNIFORM:4}, textures:{COPY_DST:1,TEXTURE_BINDING:2,RENDER_ATTACHMENT:4}},
        emitError(index, message) { listeners[index]({error:{message}}); },
        replaceExternally() { context.configure({device:{}}); },
        get destroyed() { return destroyed; }, get unconfigured() { return unconfigured; }, get submitted() { return submitted; }
    };
}""")
