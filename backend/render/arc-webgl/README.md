# WebGL2 canvas frames

Use `webGL(canvas, program)` when Arc owns drawing state. Each frame binds Arc's program, vertex array and unit-zero texture once. The normal draw path does not query WebGL state. An empty draw does not update uniforms or submit a draw. Consecutive draws with identical `scene` values share one uniform write per frame; changing any component updates it before the next draw.

Pass `WebGlStateMode.SHARED` when returning the canvas to a host renderer:

```kotlin
val renderer = webGL(canvas, program, WebGlStateMode.SHARED)
renderer.begin()
try {
    renderer.triangles(first = 0, count = 3, instances = 1, constants = scene)
} finally {
    renderer.end()
}
```

Frames always draw to the canvas, not into a host framebuffer. Shared mode restores the touched program, VAO, draw framebuffer, default draw-buffer selection, texture/sampler, viewport, clear color, color mask and raster enables. Leave the context to Arc until `end()`; pause transform feedback first and finish external queries that should not count Arc's draws. Do not expect deleted host objects, lost context state or extension-specific draw modes to be reconstructed. Calling `close()` inside an open shared frame also returns the borrowed state. Close a renderer once it is no longer needed.

Uploads borrow the input image and temporary typed arrays only for setup; the renderer keeps GPU handles, not the uploaded CPU data. Keep your own CPU inputs if you need to rebuild.

The browser owns context restoration. On `webglcontextlost`, the application decides whether to prevent the default and wait for restoration. On `webglcontextrestored`, construct a fresh renderer from the original CPU-side program and image. A renderer from the previous context generation cannot draw after restoration. WebGL2 cannot run the optional compute stage of a canvas program.

sRGB RGBA8 `ImageData` of at least 512 KiB uploads its original typed view when the context also unpacks to sRGB. Smaller images keep the native image path, avoiding two additional pixel-store queries. Arc temporarily uses tightly packed rows and restores the host's unpack row length and alignment afterwards, including for subviews with a nonzero byte offset. Browser color conversion remains active for Display-P3 sources or unpack destinations, floating-point pixels and other external images.

Run the browser contracts with `./gradlew :arc-webgl:wasmJsBrowserTest` and a Chromium installation (`CHROME_BIN` if needed). The module's trusted local headless launcher uses ANGLE/SwiftShader, so the tests can read back actual WebGL pixels and exercise context loss without a physical GPU. An explicit-GC test also checks that the renderer can still draw after all three upload inputs become unreachable.
