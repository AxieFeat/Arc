package arc.graphics.vertex

import korlibs.math.geom.Matrix4

/**
 * Geometry exposed by model loaders without depending on the optional renderer.
 */
interface MeshProvider {

    /**
     * Borrowed model primitives.
     */
    val meshes: List<Mesh>
}

/**
 * Visit each borrowed primitive with its current transform, in [MeshProvider.meshes] order. Static providers use identity.
 * This does not advance animation, bind resources or transfer ownership. Do not mutate the provider during a visit.
 *
 * @param visit Receives the mesh and the transform from its vertex coordinates into the provider's output space.
 */
inline fun MeshProvider.forEachPosedMesh(visit: (Mesh, Matrix4) -> Unit) {
    val primitives = meshes
    val posed = this as? PosedMeshProvider
    if (primitives is RandomAccess) {
        for (index in primitives.indices) {
            visit(primitives[index], posed?.meshTransform(index) ?: Matrix4.IDENTITY)
        }
    } else {
        var index = 0
        for (mesh in primitives) {
            visit(mesh, posed?.meshTransform(index) ?: Matrix4.IDENTITY)
            index++
        }
    }
}
