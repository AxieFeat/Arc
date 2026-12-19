package arc.shader

import java.nio.ByteBuffer

/**
 * Active SPIR-V vertex inputs, or null when the full vertex layout is required.
 *
 * @param code Compiled SPIR-V module.
 *
 * @return Vertex attribute locations declared by the module.
 */
fun spirvVertexLocations(code: ByteBuffer): Set<Int>? = Reflection.Stage(code, "vertex").vertexLocations()
