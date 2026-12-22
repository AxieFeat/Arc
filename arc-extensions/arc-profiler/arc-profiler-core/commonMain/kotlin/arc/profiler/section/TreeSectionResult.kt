package arc.profiler.section

import arc.annotations.ImmutableType

/**
 * This interface represents some count of result via tree.
 */
@ImmutableType
interface TreeSectionResult : SectionResult {

    /**
     * Children of this section.
     */
    override val child: List<TreeSectionResult>

    /**
     * Root section. If null - this section already root.
     */
    val root: TreeSectionResult?

    /**
     * Percentage of the immediate parent's duration. The frame root is 100 percent;
     * a child of a zero-duration parent is zero percent.
     */
    val usage: Double

    /**
     * Create pretty string of this section.
     *
     * @param level Level of recurse (Not use).
     *
     * @return Pretty string for debug in example.
     */
    fun pretty(level: Int = 0): String
}
