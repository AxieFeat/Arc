package arc.graphics.vertex

import korlibs.math.geom.Matrix4

/**
 * Optional mesh-provider capability for articulated models and transformed instances. Static [MeshProvider] implementations need not implement it.
 */
interface PosedMeshProvider : MeshProvider {

    /**
     * Read the current transform without advancing the pose or changing any rendering state.
     *
     * @param index Index in the provider's current [meshes] list.
     * @return Matrix mapping the mesh's vertex coordinates into the provider's output space.
     * @throws IndexOutOfBoundsException If [index] is outside that list.
     */
    fun meshTransform(index: Int): Matrix4
}
