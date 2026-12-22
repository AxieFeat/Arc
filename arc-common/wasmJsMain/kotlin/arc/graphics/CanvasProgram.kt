@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

/**
 * A browser vertex stream, per-instance RGBA8 colors, an external image and its shaders.
 *
 * @property vertices Four float32 words per vertex.
 * @property colors CPU-supplied RGBA8 words, or an empty array for [computedColors].
 * @property image External image source uploaded during renderer initialization.
 * @property vertex Vertex shader source for the selected backend.
 * @property fragment Fragment shader source for the selected backend.
 * @property compute Optional WebGPU shader that writes the instance color buffer instead of uploading [colors].
 * @property instanceCount Number of RGBA8 instance slots available to a draw.
 */
class CanvasProgram @Suppress("LongParameterList") private constructor(
    val vertices: FloatArray,
    val colors: IntArray,
    val image: JsAny,
    val vertex: String,
    val fragment: String,
    val compute: String?,
    val instanceCount: Int, // The private form keeps both CPU array and independent GPU count without wrapping them in another object.
) {

    init {
        require(vertices.isNotEmpty() && vertices.size % 4 == 0) { "A canvas vertex stream needs four floats per vertex" }
        require(instanceCount > 0) { "A canvas program needs at least one instance" }
    }

    /** Use one instance per supplied color. A nonempty WebGPU compute shader generates the colors instead of uploading them. */
    constructor(
        vertices: FloatArray,
        colors: IntArray,
        image: JsAny,
        vertex: String,
        fragment: String,
        compute: String? = null,
    ) : this(vertices, colors, image, vertex, fragment, compute, colors.size)

    /** Pack the supplied CPU colors into a new JavaScript Uint32Array; this does not run the compute shader. */
    fun packedColors(): JsAny {
        val data = integers(colors.size)
        for (i in colors.indices) {
            setInt(data, i, colors[i])
        }
        return data
    }

    companion object {

        private val noCpuColors = IntArray(0)

        /**
         * Allocate [instanceCount] GPU-generated RGBA8 colors without requiring a CPU array.
         * The WebGPU kernel runs once before rendering, with 64 invocations per workgroup.
         * Write each in-range index to group 0, binding 0 (a read-write storage array of u32).
         *
         * @param vertices Four float32 words per vertex.
         * @param instanceCount Positive number of instance colors, subject to the selected device's limits.
         * @param image External image source to upload.
         * @param vertex WGSL vertex shader.
         * @param fragment WGSL fragment shader.
         * @param compute Nonblank WGSL compute shader with a 64-wide workgroup and a bounds check.
         * @return WebGPU program with no CPU instance color data.
         */
        @Suppress("LongParameterList") // Mirror the existing constructor, replacing only the CPU array with its GPU count.
        fun computedColors(
            vertices: FloatArray,
            instanceCount: Int,
            image: JsAny,
            vertex: String,
            fragment: String,
            compute: String,
        ): CanvasProgram {
            require(compute.isNotBlank()) { "GPU-generated colors require a compute shader" }
            return CanvasProgram(vertices, noCpuColors, image, vertex, fragment, compute, instanceCount)
        }
    }
}

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun integers(size: Int): JsAny = js("new Uint32Array(size)")

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun setInt(data: JsAny, i: Int, value: Int): Unit = js("{ data[i] = value; }")
