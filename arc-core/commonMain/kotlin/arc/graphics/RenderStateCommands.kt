package arc.graphics

/**
 * Controls rasterization, write masks and attachment clears on the active target.
 */
interface RenderStateCommands {

    /**
     * Restricts drawing to a target-pixel rectangle; null disables rectangular clipping.
     *
     * @param rectangle Region in which fragments may update the target.
     */
    fun setScissor(rectangle: PixelRect?) {
        unsupportedRenderOperation("Scissor")
    }

    /**
     * Replaces the current color and alpha blending configuration.
     *
     * @param state State to apply to subsequent draws.
     */
    fun setBlend(state: BlendState) {
        unsupportedRenderOperation("Typed blending")
    }

    /**
     * Replaces depth testing and depth-write configuration.
     *
     * @param state State to apply to subsequent draws.
     */
    fun setDepth(state: DepthState) {
        unsupportedRenderOperation("Typed depth state")
    }

    /**
     * Selects which polygon faces are discarded.
     *
     * @param mode Faces to discard during rasterization.
     */
    fun setCull(mode: CullMode) {
        unsupportedRenderOperation("Typed culling")
    }

    /**
     * Replaces polygon, sample and clip-distance state.
     *
     * @param state State to apply to subsequent draws.
     */
    fun setRaster(state: RasterState) {
        unsupportedRenderOperation("Typed raster state")
    }

    /**
     * Selects which channels of the color attachment may be written.
     *
     * @param mask Channels that may receive fragment output.
     */
    fun setColorWrite(mask: ColorWriteMask) = colorMask(mask.red, mask.green, mask.blue, mask.alpha)

    /**
     * Replaces stencil testing and update operations for both faces.
     *
     * @param state State to apply to subsequent draws.
     */
    fun setStencil(state: StencilState) {
        unsupportedRenderOperation("Stencil masks")
    }

    /**
     * Enable depth testing for the rendering system.
     */
    fun enableDepthTest()

    /**
     * Disable depth testing in the rendering system.
     */
    fun disableDepthTest()

    /**
     * Enable face culling in the rendering system.
     */
    fun enableCull()

    /**
     * Disable face culling in the rendering system.
     */
    fun disableCull()

    /**
     * Enable blending in the rendering system.
     */
    fun enableBlend()

    /**
     * Disable blending in the rendering system.
     */
    fun disableBlend()

    /**
     * Configures the color mask for rendering operations.
     *
     * @param red The red component of the color.
     * @param green The green component of the color.
     * @param blue The blue component of the color.
     * @param alpha The alpha (transparency) component of the color.
     */
    fun colorMask(red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean)

    /**
     * Configures the writability of the depth buffer in the rendering system.
     *
     * @param value Determines whether depth writing is enabled.
     */
    fun depthMask(value: Boolean)

    /**
     * Sets the dimensions and position of the viewport.
     *
     * @param x The x-coordinate of the lower-left corner of the viewport rectangle.
     * @param y The y-coordinate of the lower-left corner of the viewport rectangle.
     * @param width The width of the viewport rectangle.
     * @param height The height of the viewport rectangle.
     */
    fun setViewport(x: Int, y: Int, width: Int, height: Int)

    /**
     * Resets the viewport to its default state.
     */
    fun resetViewport()

    /**
     * Sets the clear color for the rendering system to use when clearing the screen.
     *
     * @param red The red component of the color in ``0.0..1.0``.
     * @param green The green component of the color in ``0.0..1.0``.
     * @param blue The blue component of the color in ``0.0..1.0``.
     * @param alpha The alpha (transparency) component of the color in ``0.0..1.0``.
     */
    fun clearColor(red: Float, green: Float, blue: Float, alpha: Float)

    /**
     * Clears the selected attachments using the current clear color, depth 1 and stencil 0.
     * Scissor and write masks apply to all requested attachments.
     *
     * @param color Whether to clear the color attachment.
     * @param depth Whether to clear the depth attachment.
     * @param stencil Whether to clear the stencil attachment.
     */
    fun clear(color: Boolean = true, depth: Boolean = false, stencil: Boolean = false)
}
