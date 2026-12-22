@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.CanvasProgram
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

private const val VERTEX_STAGE = "vertex"
private const val FRAGMENT_STAGE = "fragment"

internal class CanvasResourceTest {

    @Test
    fun rejectsInvalidSetup() {
        val host = recordingHost("")
        val compute = CanvasProgram(FloatArray(4), intArrayOf(-1), host.image, VERTEX_STAGE, FRAGMENT_STAGE, "kernel")
        assertFails { webGL(host.canvas, compute) }
        assertEquals(0, host.requests)
        host.invalidateImage()
        assertFails { webGL(host.canvas, program(host.image)) }
        assertEquals(0, host.allocations)
    }

    @Test
    fun rollsBackPartialSetup() {
        val allocatedBeforeInstances = 5
        val allocatedBeforeTexture = 6
        val stages = mapOf(
            "program" to 0, VERTEX_STAGE to 2, FRAGMENT_STAGE to 3, "link" to 3,
            "array" to 3, "points" to 4, "instances" to allocatedBeforeInstances, "texture" to allocatedBeforeTexture,
        )
        for ((stage, allocations) in stages) {
            val host = recordingHost(stage)
            assertFails(stage) { webGL(host.canvas, program(host.image)) }
            assertEquals(allocations, host.allocations, stage)
            assertEquals(0, host.live, stage)
            assertEquals(0, host.invalidDeletes, stage)
        }
    }

    private fun program(image: JsAny) = CanvasProgram(FloatArray(4), intArrayOf(-1), image, VERTEX_STAGE, FRAGMENT_STAGE)
}

private external interface RecordingHost : JsAny {

    val canvas: JsAny

    val image: JsAny

    val requests: Int

    val allocations: Int

    val live: Int

    val invalidDeletes: Int

    fun invalidateImage()
}

@Suppress("UnusedParameter") // The fake fails at a selected allocation or compile/link step.
private fun recordingHost(failure: String): RecordingHost = js("""{
    let requests = 0, allocations = 0, invalidDeletes = 0, buffers = 0;
    const live = new Set();
    const make = stage => {
        if (stage === failure && stage !== 'vertex' && stage !== 'fragment') return null;
        const handle = {stage}; live.add(handle); ++allocations;
        return handle;
    };
    const remove = handle => { if (!live.delete(handle)) ++invalidDeletes; };
    const noop = () => {};
    const gl = {
        MAX_TEXTURE_SIZE:1, VERTEX_SHADER:2, FRAGMENT_SHADER:3,
        isContextLost:() => false, getParameter:name => name === 1 ? 2048 : null, useProgram:noop,
        createProgram:() => make('program'), deleteProgram:remove, linkProgram:noop,
        getProgramParameter:() => failure !== 'link', getProgramInfoLog:() => 'link failure',
        createShader:type => make(type === 2 ? 'vertex' : 'fragment'), deleteShader:remove,
        shaderSource:noop, compileShader:noop, getShaderParameter:shader => shader.stage !== failure,
        getShaderInfoLog:() => 'compile failure', attachShader:noop, detachShader:noop,
        createVertexArray:() => make('array'), deleteVertexArray:remove,
        createBuffer:() => make(++buffers === 1 ? 'points' : 'instances'), deleteBuffer:remove,
        createTexture:() => make('texture'), deleteTexture:remove
    };
    const image = {width:1, height:1};
    return {
        canvas:{getContext() { ++requests; return gl; }}, image,
        invalidateImage() { image.width = 0; }, get requests() { return requests; },
        get allocations() { return allocations; }, get live() { return live.size; }, get invalidDeletes() { return invalidDeletes; }
    };
}""")
