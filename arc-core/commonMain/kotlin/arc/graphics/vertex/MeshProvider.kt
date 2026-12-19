package arc.graphics.vertex

/**
 * Geometry exposed by model loaders without depending on the optional renderer.
 */
interface MeshProvider {

    /**
     * Borrowed model primitives.
     */
    val meshes: List<Mesh>
}
