package arc.profiler.section

import arc.annotations.ImmutableType

/**
 * This interface represents general section of profiler.
 */
@ImmutableType
interface RootSection : ActiveSection {

    /**
     * Last result of this section. If null - result not found.
     */
    override val result: TreeSectionResult?

    /**
     * Finish a frame and begin the next one. End all active children first.
     * The returned tree is not modified when later frames are recorded.
     *
     * @return Instance of [TreeSectionResult].
     */
    override fun end(): TreeSectionResult
}
