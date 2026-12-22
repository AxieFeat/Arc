package arc.graphics

import kotlin.jvm.JvmStatic
import arc.Application
import arc.Arc.single
import arc.annotations.TypeFactory
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshProvider
import arc.math.AABB
import arc.model.Model
import arc.shader.ShaderInstance
import arc.util.pattern.Cleanable
import arc.annotations.InternalApi

/**
 * This interface represents renderer of models.
 */
interface ModelHandler : Cleanable, MeshProvider {

    /**
     * Drawer of model handler.
     */
    val drawer: Drawer

    /**
     * Model, that this handler will render.
     */
    val model: Model

    /**
     * World-space bounds of the cube volumes at the current sampled pose, including cubes with culled faces.
     */
    val aabb: AABB

    /**
     * Borrowed rest geometry in section order, excluding sections without faces. Valid until the handler is released.
     */
    override val meshes: List<Mesh> get() = emptyList()

    /**
     * Borrowed, posed view for frustum culling when section vertex positions remain as uploaded. Bounds and geometry
     * are captured at construction; animation and handler transforms still apply each draw. Do not use this view after
     * rewriting vertex positions or for shaders that displace them outside the captured bounds. Submit this handler
     * directly for mutable buffers. Views expire with the handler.
     * Providers without authored bounds may return the ordinary mesh provider.
     */
    val cullableGeometry: MeshProvider get() = this

    /**
     * Advance every active group by a finite, nonnegative number of seconds. Rendering does not advance or consume a pose.
     *
     * @param delta Elapsed seconds.
     */
    fun tick(delta: Float)

    /**
     * Render this model with the supplied shader. A simple handler with no drawable faces does not bind the shader or allocate an atlas.
     *
     * @param shader Shader for rendering.
     */
    fun render(shader: ShaderInstance)

    /**
     * Start or restart the named clip on the groups it targets. Other groups keep their current clip. Unknown names do nothing.
     *
     * @param name Name of animation to play.
     */
    fun playAnimation(name: String)

    /**
     * Stop the named clip only on groups still playing it and restore their rest pose.
     *
     * @param name Name of animation to stop.
     */
    fun stopAnimation(name: String)

    /**
     * Rotate model.
     *
     * @param x X degrees.
     * @param y Y degrees.
     * @param z Z degrees.
     */
    fun rotate(x: Float = 0f, y: Float = 0f, z: Float = 0f)

    /**
     * Set scaling of model.
     *
     * @param x X scale.
     * @param y Y scale.
     * @param z Z scale.
     */
    fun scale(
        x: Float = 1f,
        y: Float = x,
        z: Float = y
    )

    /**
     * Set position of model in 3D space.
     *
     * @param x X position.
     * @param y Y position.
     * @param z Z position.
     */
    fun position(x: Float, y: Float, z: Float)

    @InternalApi
    @TypeFactory
    interface Factory {

        fun create(drawer: Drawer, model: Model): ModelHandler
    }

    companion object {

        /**
         * Wrap model with render utils. It allows render it.
         *
         * @param drawer Drawer for rendering model.
         * @param model Model to wrap.
         *
         * @return New instance of [ModelHandler].
         */
        @JvmStatic
        fun of(
            drawer: Drawer = Application.find().renderContext.drawer,
            model: Model
        ): ModelHandler {
            return single<Factory>().create(drawer, model)
        }
    }
}
