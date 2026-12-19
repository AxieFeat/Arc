package arc.renderer

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.Drawer
import arc.graphics.GraphicsDevice
import arc.graphics.IndexedCommands
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.storeColumns
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshBounds
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import korlibs.math.geom.Matrix4

/**
 * Test the support point of an axis-aligned box against each clip plane.
 *
 * @param m Transform from mesh space to clip space.
 *
 * @return True if no clip plane rejects the entire box.
 */
fun MeshBounds.visible(m: Matrix4): Boolean {
    return inside(m.v30 + m.v00, m.v31 + m.v01, m.v32 + m.v02, m.v33 + m.v03) &&
            inside(m.v30 - m.v00, m.v31 - m.v01, m.v32 - m.v02, m.v33 - m.v03) &&
            inside(m.v30 + m.v10, m.v31 + m.v11, m.v32 + m.v12, m.v33 + m.v13) &&
            inside(m.v30 - m.v10, m.v31 - m.v11, m.v32 - m.v12, m.v33 - m.v13) &&
            inside(m.v30 + m.v20, m.v31 + m.v21, m.v32 + m.v22, m.v33 + m.v23) &&
            inside(m.v30 - m.v20, m.v31 - m.v21, m.v32 - m.v22, m.v33 - m.v23)
}

private fun MeshBounds.inside(x: Float, y: Float, z: Float, w: Float): Boolean {
    val px = if (x >= 0f) max.x else min.x
    val py = if (y >= 0f) max.y else min.y
    val pz = if (z >= 0f) max.z else min.z
    return px * x + py * y + pz * z + w >= 0f
}

/**
 * One indexed mesh and one world-space box per instance. The caller owns the mesh and instance stream.
 * Compaction is unordered, so use the fixed list when draw order matters.
 */
@Suppress("MagicNumber") // Offsets match the compute shader and indirect command layout.
class Visibility(
    device: GraphicsDevice,
    private val mesh: Mesh,
    bounds: List<MeshBounds>,
    compact: Boolean = device.capabilities.geometry.indirectCount,
    private val batch: Int = device.capabilities.geometry.maxIndirectDraws
) : AutoCloseable {

    private val size = bounds.size
    private val indexBuffer = requireNotNull(mesh.indices)
    private val counted = compact && size <= batch
    private val parameters = IntArray(21)

    init {
        val geometry = device.capabilities.geometry
        require(device.capabilities.compute && geometry.indirectFirstInstance && geometry.instancing)
        require(batch in 1..geometry.maxIndirectDraws && (!counted || geometry.indirectCount))
        require(size in 1..Int.MAX_VALUE / 32 && indexBuffer.count > 0)
    }

    private val boxes = device.createBuffer(BufferDescription(size * 32L, setOf(BufferUsage.STORAGE)))
    val arguments = try {
        val data = BufferFactory.Default.allocate(size * 32, ByteOrder.LITTLE_ENDIAN)
        try {
            bounds.forEachIndexed { index, box ->
                val offset = index * 32
                data[offset] = box.min.x
                data[offset + 4] = box.min.y
                data[offset + 8] = box.min.z
                data[offset + 12] = 0f
                data[offset + 16] = box.max.x
                data[offset + 20] = box.max.y
                data[offset + 24] = box.max.z
                data[offset + 28] = 0f
            }
            boxes.write(data)
        } finally {
            data.freeNativeMemory()
        }
        val usage = setOf(BufferUsage.STORAGE, BufferUsage.INDIRECT, BufferUsage.TRANSFER_SOURCE)
        device.createBuffer(BufferDescription(4L + size * IndexedCommands.BYTES.toLong(), usage))
    } catch (failure: Throwable) {
        boxes.close()
        throw failure
    }

    private val pipeline = try {
        val layout = listOf(ComputeBinding(StorageAccess.READ), ComputeBinding(StorageAccess.WRITE))
        device.createComputePipeline(CULL, layout, parameters.size)
    } catch (failure: Throwable) {
        arguments.close()
        boxes.close()
        throw failure
    }

    private val resources = listOf(StorageBuffer(BufferRange(boxes)), StorageBuffer(BufferRange(arguments)))
    private val commands = (0 until size step batch).map { first ->
        val range = BufferRange(arguments, 4L + first * IndexedCommands.BYTES.toLong())
        val counter = if (counted) BufferRange(arguments, 0, 4) else null
        IndexedCommands(range, minOf(size - first, batch), count = counter)
    }

    fun cull(camera: Matrix4) {
        camera.storeColumns(parameters)
        parameters[16] = size
        parameters[17] = indexBuffer.count
        parameters[18] = indexBuffer.firstIndex
        parameters[19] = indexBuffer.baseVertex
        if (counted) {
            parameters[20] = -1
            pipeline.dispatch(resources, 1, constants = parameters)
        }
        parameters[20] = if (counted) 1 else 0
        pipeline.dispatch(resources, (size + 63) / 64, constants = parameters)
    }

    fun draw(drawer: Drawer, instances: InstanceBuffer) {
        require(instances.count >= size)
        for (command in commands) {
            drawer.drawIndexedIndirect(mesh, command, instances)
        }
    }

    override fun close() {
        pipeline.close()
        arguments.close()
        boxes.close()
    }
}

private const val CULL = """
    #version 450
    layout(local_size_x = 64) in;
    layout(std430, binding = 0) readonly buffer Boxes { vec4 bounds[]; };
    layout(std430, binding = 1) buffer Commands { uint count; uint words[]; };
    layout(push_constant) uniform Parameters {
        mat4 camera;
        uint size;
        uint indices;
        uint first;
        int base;
        int mode;
    };

    bool inside(vec4 plane, vec3 lo, vec3 hi) {
        vec3 p = mix(lo, hi, greaterThanEqual(plane.xyz, vec3(0)));
        return dot(plane.xyz, p) + plane.w >= 0.0;
    }

    void main() {
        uint i = gl_GlobalInvocationID.x;
        if (mode < 0) {
            if (i == 0) count = 0;
            return;
        }
        if (i >= size) return;
        vec3 lo = bounds[i * 2].xyz;
        vec3 hi = bounds[i * 2 + 1].xyz;
        mat4 m = transpose(camera);
        bool show = true;
        for (int j = 0; j < 3; j++) {
            show = show && inside(m[3] + m[j], lo, hi) && inside(m[3] - m[j], lo, hi);
        }
        uint slot = i;
        if (mode > 0) {
            if (!show) return;
            slot = atomicAdd(count, 1);
        } else if (i == 0) count = size;

        uint offset = slot * 5;
        words[offset] = indices;
        words[offset + 1] = show ? 1 : 0;
        words[offset + 2] = first;
        words[offset + 3] = uint(base);
        words[offset + 4] = i;
    }
"""
