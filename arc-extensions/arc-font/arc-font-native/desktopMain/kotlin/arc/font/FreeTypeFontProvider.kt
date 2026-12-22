package arc.font

import org.lwjgl.system.Configuration
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.util.freetype.FT_Face
import org.lwjgl.util.freetype.FreeType
import org.lwjgl.util.harfbuzz.HarfBuzz
import org.lwjgl.util.harfbuzz.hb_glyph_info_t
import org.lwjgl.util.harfbuzz.hb_glyph_position_t
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

internal class FreeTypeFontProvider : FontProvider {

    private val thread = Thread.currentThread()
    private val library: Long
    private val faces = LinkedHashMap<String, NativeFace>()
    private var closed = false
    private var shapingBuffer = 0L

    init {
        // LWJGL FreeType embeds HarfBuzz with hb_ft_*; standalone HarfBuzz does not.
        Configuration.HARFBUZZ_LIBRARY_NAME.set(FreeType.getLibrary())
        library = MemoryStack.stackPush().use { stack ->
            val result = stack.mallocPointer(1)
            checkFreeType(FreeType.FT_Init_FreeType(result), "initialize FreeType")
            result[0]
        }
    }

    private fun checkThread() {
        check(Thread.currentThread() === thread) { "Native font provider must be used on its owner thread" }
        check(!closed) { "Native font provider is closed" }
    }

    override fun load(id: String, data: ByteArray, faceIndex: Int, version: Long): FontFace {
        checkThread()
        require(id.isNotBlank() && data.isNotEmpty() && faceIndex >= 0 && version >= 0)
        require(id !in faces) { "Font face '$id' is already loaded; use a new identity for replacement" }

        val storage = MemoryUtil.memAlloc(data.size)
        storage.put(data).flip()
        var face: FT_Face? = null

        try {
            face = MemoryStack.stackPush().use { stack ->
                val result = stack.mallocPointer(1)
                checkFreeType(FreeType.FT_New_Memory_Face(library, storage, faceIndex.toLong(), result), "load '$id'")
                FT_Face.create(result[0])
            }
            val native = NativeFace(id, version, face, storage)
            faces[id] = native

            return native
        } catch (failure: Throwable) {
            face?.let { FreeType.FT_Done_Face(it) }
            MemoryUtil.memFree(storage)
            throw failure
        }
    }

    override fun cleanup() {
        check(Thread.currentThread() === thread) { "Native font provider must be closed on its owner thread" }
        if (closed) return

        faces.values.forEach { it.release() }
        faces.clear()
        if (shapingBuffer != 0L) {
            HarfBuzz.hb_buffer_destroy(shapingBuffer)
            shapingBuffer = 0L
        }
        FreeType.FT_Done_FreeType(library)
        closed = true
    }

    private fun createShapingBuffer(): Long {
        val buffer = HarfBuzz.hb_buffer_create()
        if (buffer == 0L || !HarfBuzz.hb_buffer_allocation_successful(buffer)) {
            if (buffer != 0L) HarfBuzz.hb_buffer_destroy(buffer)
            error("Cannot allocate HarfBuzz buffer")
        }
        return buffer
    }

    private fun borrowShapingBuffer(length: Int): Long {
        if (length > RETAINED_TEXT_LIMIT) return createShapingBuffer()
        if (shapingBuffer == 0L) shapingBuffer = createShapingBuffer()
        return shapingBuffer
    }

    private fun releaseShapingBuffer(buffer: Long) {
        if (buffer == shapingBuffer && HarfBuzz.hb_buffer_allocation_successful(buffer)) {
            // Clear direction, script, language and glyph contents while retaining normal-sized storage.
            HarfBuzz.hb_buffer_clear_contents(buffer)
        } else {
            if (buffer == shapingBuffer) shapingBuffer = 0L
            HarfBuzz.hb_buffer_destroy(buffer)
        }
    }

    private inner class NativeFace(
        override val id: String,
        override val version: Long,
        private val face: FT_Face,
        private val storage: ByteBuffer
    ) : FontFace {

        private var currentSize = -1f
        private val scalable = FreeType.FT_IS_SCALABLE(face)
        private var strikeScale = 1f
        private val hbFont: Long

        init {
            setSize(16f)
            hbFont = HarfBuzz.hb_ft_font_create_referenced(face.address())
            check(hbFont != 0L) { "Cannot create HarfBuzz font '$id'" }
            val flags = if (scalable) FreeType.FT_LOAD_NO_HINTING or FreeType.FT_LOAD_NO_BITMAP else FreeType.FT_LOAD_DEFAULT
            HarfBuzz.hb_ft_font_set_load_flags(hbFont, flags)
        }

        private fun setSize(size: Float) {
            require(size.isFinite() && size > 0) { "Font size must be positive and finite" }
            if (size == currentSize) return

            if (scalable) {
                checkFreeType(FreeType.FT_Set_Char_Size(face, 0, max(1L, (size * 64.0).roundToLong()), FONT_DPI, FONT_DPI), "set size of '$id'")
                strikeScale = 1f
            } else {
                strikeScale = selectStrike(size)
            }
            currentSize = size
        }

        private fun selectStrike(size: Float): Float {
            val strikes = checkNotNull(face.available_sizes()) { "Font '$id' has no bitmap strikes" }
            var selected = -1
            var distance = Float.POSITIVE_INFINITY
            for (index in 0 until strikes.remaining()) {
                val pixels = strikes[index].y_ppem() / 64f
                if (pixels <= 0f) continue
                val delta = abs(pixels - size)
                if (delta < distance) {
                    selected = index
                    distance = delta
                }
            }
            check(selected >= 0) { "Font '$id' has no usable bitmap strike" }
            checkFreeType(FreeType.FT_Select_Size(face, selected), "select strike of '$id'")
            return size / (strikes[selected].y_ppem() / 64f)
        }

        private fun prepare(size: Float) {
            checkThread()
            if (size != currentSize) {
                setSize(size)
                HarfBuzz.hb_ft_font_changed(hbFont)
            }
        }

        override fun contains(codepoint: Int): Boolean {
            checkThread()
            require(Character.isValidCodePoint(codepoint))
            return FreeType.FT_Get_Char_Index(face, codepoint.toLong()) != 0
        }

        override fun metrics(size: Float): FontMetrics {
            prepare(size)
            val metrics = checkNotNull(face.size()).metrics()
            val ascent = max(0f, metrics.ascender() / 64f * strikeScale)
            val descent = max(0f, -metrics.descender() / 64f * strikeScale)
            return FontMetrics(ascent, descent, max(0f, metrics.height() / 64f * strikeScale - ascent - descent))
        }

        override fun shape(text: String, size: Float, direction: FontDirection, language: String): ShapedRun {
            prepare(size)
            val metrics = metrics(size)
            val buffer = borrowShapingBuffer(text.length)

            try {
                HarfBuzz.hb_buffer_set_cluster_level(buffer, HarfBuzz.HB_BUFFER_CLUSTER_LEVEL_MONOTONE_GRAPHEMES)
                HarfBuzz.hb_buffer_add_utf16(buffer, text, 0, text.length)
                HarfBuzz.hb_buffer_guess_segment_properties(buffer)
                HarfBuzz.hb_buffer_set_direction(buffer, if (direction == FontDirection.RTL) HarfBuzz.HB_DIRECTION_RTL else HarfBuzz.HB_DIRECTION_LTR)
                HarfBuzz.hb_buffer_set_language(buffer, HarfBuzz.hb_language_from_string(language))
                HarfBuzz.hb_shape(hbFont, buffer, null)
                check(HarfBuzz.hb_buffer_allocation_successful(buffer)) { "Cannot shape text for '$id'" }

                val infos = HarfBuzz.hb_buffer_get_glyph_infos(buffer)
                val positions = HarfBuzz.hb_buffer_get_glyph_positions(buffer)
                if (infos == null || positions == null) return ShapedRun(text, direction, size, metrics, emptyList())

                val glyphs = collectGlyphs(infos, positions, text.length, direction, strikeScale)

                return ShapedRun(text, direction, size, metrics, glyphs)
            } finally {
                releaseShapingBuffer(buffer)
            }
        }

        override fun rasterize(glyphId: Int, size: Float, pixelsPerUnit: Float): RasterGlyph {
            require(glyphId >= 0 && pixelsPerUnit.isFinite() && pixelsPerUnit > 0)
            prepare(size * pixelsPerUnit)
            val flags = if (FreeType.FT_HAS_COLOR(face)) FreeType.FT_LOAD_DEFAULT or FreeType.FT_LOAD_COLOR else FreeType.FT_LOAD_DEFAULT
            checkFreeType(FreeType.FT_Load_Glyph(face, glyphId, flags), "load glyph $glyphId from '$id'")
            val slot = checkNotNull(face.glyph())
            checkFreeType(FreeType.FT_Render_Glyph(slot, FreeType.FT_RENDER_MODE_NORMAL), "rasterize glyph $glyphId from '$id'")

            val bitmap = slot.bitmap()
            val coverage = BitmapCoverage(bitmap.width(), bitmap.rows(), bitmap.pitch(), bitmap.pixel_mode().toInt(), bitmap.num_grays().toInt())
            val pixels = if (coverage.sourceSize == 0) ByteArray(0) else coverage.read(checkNotNull(bitmap.buffer(coverage.sourceSize)))
            return coverage.raster(pixels, slot.bitmap_left(), slot.bitmap_top(), strikeScale)
        }

        fun release() {
            HarfBuzz.hb_font_destroy(hbFont)
            FreeType.FT_Done_Face(face)
            MemoryUtil.memFree(storage)
        }
    }

    companion object {

        private const val RETAINED_TEXT_LIMIT = 4096
        private const val FONT_DPI = 72
    }
}

/**
 * MONOTONE_GRAPHEMES returns adjacent equal clusters and monotone visual order:
 * increasing for LTR, decreasing for RTL. Walk each cluster group once rather than
 * sorting boxed indices and building a map of all ranges.
 */
private fun collectGlyphs(
    infos: hb_glyph_info_t.Buffer,
    positions: hb_glyph_position_t.Buffer,
    textLength: Int,
    direction: FontDirection,
    scale: Float
): List<ShapedGlyph> {
    val count = infos.remaining()
    val result = ArrayList<ShapedGlyph>(count)
    var first = 0
    var upper = textLength
    while (first < count) {
        val cluster = infos[first].cluster()
        var next = first + 1
        while (next < count && infos[next].cluster() == cluster) {
            next++
        }
        val end = if (direction == FontDirection.RTL) upper else if (next < count) infos[next].cluster() else textLength
        for (index in first until next) {
            val info = infos[index]
            val position = positions[index]
            result.add(ShapedGlyph(
                info.codepoint(), cluster, end,
                position.x_advance() / 64f * scale, -position.y_advance() / 64f * scale,
                position.x_offset() / 64f * scale, -position.y_offset() / 64f * scale
            ))
        }
        upper = cluster
        first = next
    }
    return result
}
