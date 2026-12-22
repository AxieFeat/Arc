package arc.renderer

import arc.graphics.Camera
import arc.graphics.RenderTarget
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshProvider
import arc.graphics.vertex.forEachPosedMesh
import arc.util.Color
import korlibs.math.geom.Matrix4

/**
 * Records draw commands within one begin and end pair.
 */
interface Renderer : AutoCloseable {

    /**
     * Counters reported by the renderer.
     */
    val statistics: RenderStats

    /**
     * Begin collecting draw commands for the current frame.
     *
     * @param viewProjection Combined transform from world space to clip space.
     * @param target Optional destination for the recorded commands.
     */
    fun begin(viewProjection: Matrix4, target: RenderTarget? = null)

    /**
     * Begin recording with the current camera transform.
     *
     * @param camera Camera supplying the combined transform.
     * @param target Optional render target.
     */
    fun begin(camera: Camera, target: RenderTarget? = null) {
        begin(camera.combined, target)
    }

    /**
     * Record a mesh in the active session.
     *
     * @param mesh Geometry and index ranges.
     * @param material Surface shared by compatible draws.
     * @param transform Model transform in world space.
     * @param tint Per-object color.
     */
    fun draw(mesh: Mesh, material: Material, transform: Matrix4 = Matrix4.IDENTITY, tint: Color = material.tint)

    /**
     * Record a prepared renderable.
     *
     * @param renderable Mesh, material and transform to submit.
     */
    fun draw(renderable: Renderable) {
        draw(renderable.mesh, renderable.material, renderable.transform)
    }

    /**
     * Record every mesh supplied by a model at its current pose. Static mesh providers retain their original behavior.
     *
     * @param model Provider of the meshes to submit.
     * @param material Surface shared by the model.
     * @param transform Parent-to-world transform, applied after each mesh's own pose.
     */
    fun draw(model: MeshProvider, material: Material, transform: Matrix4 = Matrix4.IDENTITY) {
        model.forEachPosedMesh { mesh, pose ->
            val world = when {
                pose === Matrix4.IDENTITY -> transform
                transform === Matrix4.IDENTITY -> pose
                else -> transform * pose
            }
            draw(mesh, material, world)
        }
    }

    /**
     * Submit the pending draw commands and end the session.
     */
    fun end()

    /**
     * Discard outstanding commands and release the active session.
     */
    fun cancel()

    /**
     * Record and submit commands using a camera.
     *
     * @param camera Camera supplying the combined transform.
     * @param target Optional render target.
     * @param block Commands recorded during this session.
     */
    fun render(camera: Camera, target: RenderTarget? = null, block: Renderer.() -> Unit) {
        render(camera.combined, target, block)
    }

    /**
     * Run one session and discard unfinished commands if recording fails.
     *
     * @param viewProjection Combined transform from world space to clip space.
     * @param target Optional destination for the submitted commands.
     * @param block Commands recorded during this session.
     */
    fun render(viewProjection: Matrix4 = Matrix4.IDENTITY, target: RenderTarget? = null, block: Renderer.() -> Unit) {
        begin(viewProjection, target)
        try {
            block()
            end()
        } finally {
            cancel()
        }
    }
}
