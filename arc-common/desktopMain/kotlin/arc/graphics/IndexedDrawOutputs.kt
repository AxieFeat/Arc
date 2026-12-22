package arc.graphics

import arc.annotations.InternalApi
import java.nio.IntBuffer

/** Per-draw-buffer blend enables, color write masks, blend factors and equations for immediate backends. */
@InternalApi
class IndexedDrawOutputs @PublishedApi internal constructor(
    @PublishedApi internal val enabled: BooleanArray,
    @PublishedApi internal val masks: IntArray,
    @PublishedApi internal val parameters: IntArray,
) {

    /** A slot of -1 broadcasts a value that was identical for every output; otherwise restore each index. */
    inline fun restore(
        enable: (Int, Boolean) -> Unit,
        colorMask: (Int, Boolean, Boolean, Boolean, Boolean) -> Unit,
        blend: (Int, Int, Int, Int, Int) -> Unit,
        equation: (Int, Int, Int) -> Unit,
    ) {
        if (enabled.all { it == enabled[0] }) {
            enable(-1, enabled[0])
        } else {
            enabled.forEachIndexed(enable)
        }
        val commonMask = masks.all { it == masks[0] }
        for (index in 0 until if (commonMask) 1 else masks.size) {
            val mask = masks[index]
            colorMask(if (commonMask) -1 else index, mask and 1 != 0, mask and 2 != 0, mask and 4 != 0, mask and 8 != 0)
        }
        val commonBlend = matchesFirst(0, 4)
        val count = parameters.size / COMPONENTS
        for (index in 0 until if (commonBlend) 1 else count) {
            val offset = index * COMPONENTS
            blend(if (commonBlend) -1 else index, parameters[offset], parameters[offset + 1], parameters[offset + 2], parameters[offset + 3])
        }
        val commonEquation = matchesFirst(4, COMPONENTS)
        for (index in 0 until if (commonEquation) 1 else count) {
            val offset = index * COMPONENTS + 4
            equation(if (commonEquation) -1 else index, parameters[offset], parameters[offset + 1])
        }
    }

    @PublishedApi
    internal fun matchesFirst(start: Int, end: Int): Boolean {
        var offset = COMPONENTS
        while (offset < parameters.size) {
            for (component in start until end) {
                if (parameters[offset + component] != parameters[component]) return false
            }
            offset += COMPONENTS
        }
        return true
    }

    companion object {

        @PublishedApi
        internal const val COMPONENTS = 6

        /**
         * Captures each output of the current context. GL exposes independent enables and masks even
         * where factors and equations are global. When [indexedBlend] is false [parameter] receives slot -1.
         * Component order is source/destination RGB, source/destination alpha, then RGB/alpha equation.
         */
        inline fun capture(
            count: Int,
            indexedBlend: Boolean,
            enable: (Int) -> Boolean,
            colorMask: (Int) -> Int,
            parameter: (Int, Int) -> Int,
        ): IndexedDrawOutputs {
            require(count in 1..Int.MAX_VALUE / COMPONENTS) { "Invalid draw buffer count: $count" }
            val outputs = if (indexedBlend) count else 1
            val parameters = IntArray(outputs * COMPONENTS)
            for (index in 0 until outputs) {
                for (component in 0 until COMPONENTS) {
                    parameters[index * COMPONENTS + component] = parameter(if (indexedBlend) index else -1, component)
                }
            }
            return IndexedDrawOutputs(BooleanArray(count) { enable(it) }, IntArray(count) { colorMask(it) }, parameters)
        }

        /** Packs the four RGBA components returned by an integer color-mask query. */
        fun colorBits(values: IntBuffer): Int = values[0] or (values[1] shl 1) or (values[2] shl 2) or (values[3] shl 3)
    }
}
