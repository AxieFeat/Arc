package arc.renderer

// Keep the common fragment-stage range shared and immutable. Unusual larger layouts still work.
private const val COMMON_UNIT_COUNT = 16
private val COMMON_PREFIXES = List(COMMON_UNIT_COUNT + 1, ::TextureUnitPrefix)
private val SOURCE_UNIFORMS = Array(COMMON_UNIT_COUNT) { unit -> "source$unit" }

internal fun fullscreenTextureUnits(count: Int): Set<Int> = COMMON_PREFIXES.getOrNull(count) ?: TextureUnitPrefix(count)

internal fun fullscreenSourceUniform(unit: Int): String = SOURCE_UNIFORMS.getOrNull(unit) ?: "source$unit"

private class TextureUnitPrefix(override val size: Int) : AbstractSet<Int>() {

    override fun contains(element: Int): Boolean = element >= 0 && element < size

    override fun iterator(): Iterator<Int> = (0 until size).iterator()
}
