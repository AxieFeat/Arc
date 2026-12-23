# Native font tests and allocation benchmark

The provider uses the pinned LWJGL FreeType/HarfBuzz libraries. To exercise Unicode shaping, RTL, ligatures, combining marks, glyph rasterization and cleanup, supply a local font with Latin and Arabic support, for example DejaVu Sans on Linux:

```sh
./gradlew :arc-extensions:arc-font:arc-font-native:desktopTest \
  -Parc.font.testFile=/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf

./gradlew :arc-extensions:arc-font:arc-font-native:benchmarkNativeFont \
  -Parc.font.testFile=/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf
```

The benchmark performs 4,000 shapes per round (alternating fixed LTR and RTL runs), prints the glyph count and reports HotSpot thread-allocated heap bytes. Use fresh JVMs on the same host and compare warmed rounds. In two baseline and two optimized JVMs, the last warmed round allocated 19,984–24,496 bytes per shape before and 4,824 bytes after, with exactly 384,000 glyphs per round. Native buffers are reused only for input runs of up to 4,096 UTF-16 code units; larger inputs get temporary buffers. This is native font CPU shaping, not rendering or FPS performance.

The cluster walk relies on [HarfBuzz's monotonic grapheme guarantee](https://harfbuzz.github.io/working-with-harfbuzz-clusters.html). Glyphs and raster bytes remain copied into owned public results.

Bitmap-only fonts can now select the nearest embedded strike and scale advances, metrics, bearings and coverage to the requested size. Grayscale, packed 1/2/4-bit coverage and BGRA alpha are handled (the current RasterGlyph API returns a coverage mask, not full color). For a real color bitmap-font regression, supply Noto Color Emoji:

```sh
./gradlew :arc-extensions:arc-font:arc-font-native:desktopTest \
  -Parc.font.bitmapTestFile=/usr/share/fonts/truetype/noto/NotoColorEmoji.ttf
```

On the tested DejaVu/Noto fonts, the old provider rejected Noto Color Emoji while trying to set a non-strike size; the new provider shaped the emoji and rasterized coverage at 1× and 2× density. Tests also cover padded/reversed rows, packed coverage, alpha extraction and invalid buffer pitches.
