package arc.graphics

/**
 * Runs [block] on this context inside a restoring render scope. No target is bound,
 * cleared, resized or presented implicitly. The scope closes on return or failure,
 * before the caller resumes, even when [block] returns from its enclosing function.
 *
 * @param R Result type returned by the command block.
 * @param textureUnits Every texture unit the block may change, or null to preserve all units.
 * @param block Commands to execute on the creating render thread.
 * @return Result of [block].
 * @see RenderContext.beginScopedPass
 */
inline fun <R> RenderContext.scopedPass(textureUnits: Set<Int>? = null, block: RenderContext.() -> R): R =
    beginScopedPass(textureUnits).use { block() }

/**
 * Binds a borrowed offscreen [target] and sets the viewport to its full extent for [block].
 * The previous target and viewport are restored even if binding, viewport setup or drawing fails.
 * The target is not cleared or closed; it must remain live and must not be resized inside the pass.
 *
 * @param R Result type returned by the command block.
 * @param target Destination owned by the caller and compatible with this context.
 * @param textureUnits Every texture unit the block may change, or null to preserve all units.
 * @param block Commands to execute after the target and viewport are bound.
 * @return Result of [block].
 * @see scopedPass
 */
inline fun <R> RenderContext.renderTo(target: RenderTarget, textureUnits: Set<Int>? = null, block: RenderContext.() -> R): R =
    scopedPass(textureUnits) {
        bindTarget(target)
        setViewport(0, 0, target.width, target.height)
        block()
    }
