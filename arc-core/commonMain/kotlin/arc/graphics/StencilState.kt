package arc.graphics

/**
 * Stencil state for both faces. Mask geometry uses ordinary draw calls while color/depth writes are disabled.
 * Callers must own the stencil attachment/bits; this API never clears an application's stencil implicitly.
 *
 * @property enabled Enables stencil testing.
 * @property comparison Compares masked reference and stored stencil values.
 * @property reference Reference used for comparison and replacement.
 * @property compareMask Selects bits participating in comparison.
 * @property writeMask Selects bits that operations may modify.
 * @property stencilFail Operation when stencil testing fails.
 * @property depthFail Operation when stencil passes but depth fails.
 * @property pass Operation when both tests pass.
 */
data class StencilState(
    val enabled: Boolean = false,
    val comparison: CompareFunction = CompareFunction.ALWAYS,
    val reference: Int = 0,
    val compareMask: Int = -1,
    val writeMask: Int = -1,
    val stencilFail: StencilOperation = StencilOperation.KEEP,
    val depthFail: StencilOperation = StencilOperation.KEEP,
    val pass: StencilOperation = StencilOperation.KEEP,
)
