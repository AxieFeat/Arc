# Bitmap text layout

`GlyphFont.measure(text)` returns the widest line's advance, the total height of
the line boxes, the number of lines, and the number of glyph rectangles.
Measurements use atlas pixels before the matrix transform and do not create a
draw buffer. For example, `font.measure("Score: 12\nLevel: 3").width` can size
a HUD label before calling `font.prepare(matrix, text)`.

The first line keeps its original lower-left origin. Each LF, CR or CRLF resets x
to zero and lowers the next baseline by `font.lineHeight` (the tallest nonempty
bitmap). A blank or trailing line still takes that height. Empty text has zero
lines. Supported spaces count toward width even at the end of a line; missing
glyphs are skipped. Supplementary characters look up one Unicode code point,
not two UTF-16 units. These are logical line boxes, not tight bounds of the
painted pixels; the bitmap backend does not perform shaping or automatic wrapping.

The built-in atlas indexes character aliases and Unicode code points once.
Contiguous alphabets use a compact directly indexed range; sparse fonts use
primitive buckets and links rather than a table stretching to the largest
code point. Missing glyphs still advance by zero, and duplicate aliases still
resolve to the first supplied glyph.

For a reproducible HotSpot heap check, set
`JAVA_TOOL_OPTIONS=-Darc.tests.bitmapGlyphAllocations=true` before running
`:arc-extensions:arc-font:arc-font-simple:desktopTest`. The probe walks long
Cyrillic and mixed supplementary labels, including characters missing from a
Latin-only bitmap font. It checks lookup allocations, not FPS.
