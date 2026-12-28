package arc.graphics

import arc.shader.ShaderInstance
import arc.texture.Texture

/**
 * This interface represents the manager of rendering.
 */
interface RenderContext : RenderStateCommands {

    /**
     * Optional framebuffer operations for this generation, or `null` when unsupported.
     */
    public val framebuffer: FramebufferAccess? get() = null

    /**
     * Resource factory for the current lifetime of the graphics context.
     */
    val device: GraphicsDevice get() = unsupportedRenderOperation("Graphics device")

    /**
     * Current native-context generation, or zero when no tracked context is current.
     */
    val resourceGeneration: Long get() = 0L

    /**
     * Generation of a backend-owned presentation surface, including same-size replacements.
     * Zero indicates that the window system manages the default framebuffer.
     */
    val surfaceGeneration: Long get() = 0L

    /**
     * Operations and limits supported by the current backend instance.
     */
    val capabilities: RenderCapabilities get() = RenderCapabilities()

    /**
     * Shader in the current context.
     */
    val shader: ShaderInstance

    /**
     * Texture bound to unit zero in the current context.
     */
    val texture: Texture

    /**
     * Drawer of the render system.
     */
    val drawer: Drawer

    /**
     * Releases backend-owned presentation resources between frames. The next frame acquires
     * a new surface on the same device. Window-managed framebuffers need no explicit release.
     */
    fun releaseSurface() {}

    /**
     * Saves the current rendering state without clearing or presenting. Close in LIFO order on the same thread.
     * Restores target, viewport, scissor, pipeline, texture and buffer bindings even after drawing throws.
     * Null [textureUnits] captures all units. Otherwise pass every unit that may be modified in this scope.
     * A texture bound without an explicit unit uses unit zero.
     *
     * @param textureUnits Units to preserve, or null to use the default set.
     *
     * @return Scope that restores the saved rendering state when closed.
     */
    fun beginScopedPass(textureUnits: Set<Int>? = null): AutoCloseable = unsupportedRenderOperation("Scoped render passes")

    /**
     * Creates an owned sampler without modifying texture parameters.
     *
     * @param sampling Filtering and wrapping options.
     *
     * @return Owned sampler implementing the requested sampling state.
     */
    fun createSampler(sampling: TextureSampling): TextureSampler = unsupportedRenderOperation("Texture samplers")

    /**
     * Binds a sampler to a texture unit; null restores texture-owned sampling parameters.
     *
     * @param sampler Sampling state to bind.
     * @param unit Texture unit to update.
     */
    fun bindSampler(sampler: TextureSampler?, unit: Int = 0) {
        unsupportedRenderOperation("Texture samplers")
    }

    /**
     * Copies tightly packed top-to-bottom RGBA8 bytes. Caller retains the bytes; the returned texture is owned.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     * @param rgba Pixels in red, green, blue and alpha order.
     *
     * @return Owned texture initialized from the supplied RGBA8 data.
     */
    fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture = unsupportedRenderOperation("RGBA textures")

    /**
     * Creates an owned RGBA8 target, optionally with a combined depth/stencil attachment.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     * @param depthStencil Whether to allocate a depth and stencil attachment.
     *
     * @return Owned target and its attachments.
     */
    fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean = false): RenderTarget =
        unsupportedRenderOperation("Render targets")

    /**
     * Selects the target without clearing it. Null selects the default window framebuffer.
     *
     * @param target Destination of the rendering operation.
     */
    fun bindTarget(target: RenderTarget?) {
        unsupportedRenderOperation("Render targets")
    }

    /**
     * Explicitly clears the bound target, respecting scissor/write masks. Requested depth/stencil values are 1/0.
     *
     * @param red Red component of the clear color.
     * @param green Green component of the clear color.
     * @param blue Blue component of the clear color.
     * @param alpha Alpha component of the clear color.
     * @param depth Whether to clear the depth attachment.
     * @param stencil Whether to clear the stencil attachment.
     */
    fun clearTarget(red: Float, green: Float, blue: Float, alpha: Float, depth: Boolean = false, stencil: Boolean = false) {
        clearColor(red, green, blue, alpha)
        clear(true, depth, stencil)
    }

    /**
     * Bind specific shader in current context.
     *
     * @param shader Shader to bind.
     */
    fun bindShader(shader: ShaderInstance)

    /**
     * Bind specific texture in current context.
     *
     * @param texture Texture to bind.
     */
    fun bindTexture(texture: Texture)

    /**
     * Binds a texture to the specified sampler unit. Null removes the binding.
     *
     * @param texture Texture to bind to the selected unit.
     * @param unit Texture unit to update.
     */
    fun bindTexture(texture: Texture?, unit: Int) {
        if (unit != 0) unsupportedRenderOperation("Additional texture units")
        if (texture == null) this.texture.unbind() else bindTexture(texture)
    }

    /**
     * Initializes a new rendering frame by preparing the rendering system.
     */
    fun beginFrame()

    /**
     * Completes the rendering process for the current frame.
     */
    fun endFrame()
}

internal fun unsupportedRenderOperation(operation: String): Nothing =
    throw UnsupportedOperationException("$operation are unavailable in this render context")
