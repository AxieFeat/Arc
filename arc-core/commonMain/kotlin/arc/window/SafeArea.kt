package arc.window

/**
 * Unusable edges in logical display units.
 * @property left Left inset.
 * @property top Top inset.
 * @property right Right inset.
 * @property bottom Bottom inset.
 */
data class SafeArea(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {

    init {
        require(left >= 0f && top >= 0f && right >= 0f && bottom >= 0f)
    }
}
