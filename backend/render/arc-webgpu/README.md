# WebGPU canvas frames

Await `webGPU(canvas, program, lost)`, then bracket each group of `triangles` calls with `begin()` and `end()`. The renderer rejects nested frames and commands outside a frame. Empty vertex or instance ranges record no draw, allocate no uniform slot and do not write scene data. Closing an open frame discards it instead of submitting it. When the browser reports device loss, Arc discards the open frame before calling `lost`. Further begin, draw and end calls fail without issuing GPU commands, even if the canvas still reports the lost device. Recreate the renderer on a new device to resume drawing.

Use `CanvasProgram(vertices, colors, image, vertex, fragment)` to upload CPU-supplied packed RGBA8 colors. If a WebGPU kernel generates the entire instance stream, pass a count instead:

```kotlin
val program = CanvasProgram.computedColors(vertices, instanceCount = trees, image, vertex, fragment, compute = treeColors)
```

The kernel writes one RGBA8 word per instance to `@group(0) @binding(0) var<storage, read_write> colors: array<u32>`. Arc dispatches `ceil(instanceCount / 64)` workgroups once before drawing. Use `@workgroup_size(64)` and skip invocations whose index is outside `arrayLength(&colors)`. Neither the count-only factory nor an existing program with a compute shader stages or uploads CPU colors. Plain CPU-color programs still upload exactly once. Counts must be positive; buffers, storage bindings and the one-dimensional dispatch must fit the device's limits. WebGL2 does not support compute-generated colors.

Scene constants occupy four float32 words. Consecutive identical scenes need no new bind. Up to eight distinct scenes use a small linear cache. Larger palettes can reuse slots through a lazily allocated, 256-entry frame-local index. Index collisions may produce misses, never incorrect constants; the indexed search probes at most eight candidate entries. An encoded draw's constants remain unchanged until submission even when later draws use different values. Reusing the same slots in a subsequent frame avoids unchanged uploads, but still binds the scene for the new render pass. Geometry, images and the caller's shader/constant arrays are not modified. The renderer retains the uploaded GPU resources, not the source image or temporary vertex and color arrays. Closing detaches device error/abort listeners and destroys that renderer's own device.

When many different scenes are live, their constants use aligned dynamic offsets in shared uniform buffers. Pages grow from one slot to at most 64; each page needs one bind group. The first two distinct scenes need only 16 bytes each. Further slots include the device's required alignment padding, trading requested buffer capacity for fewer native GPU objects.

The renderer starts from slot zero each frame. It retains capacity for the largest number of slot misses in **one** frame (at worst, that frame's nonempty draw count), including spare slots in the last page. It does not keep a map of all colors used over the renderer's lifetime. A one-off large frame can retain its peak capacity until close. Later frames may rewrite slots: scene writes and render submissions are ordered on the same GPU queue, and live pages are never destroyed when advancing to the next frame.

When the browser exposes `GPUCanvasContext.getConfiguration()`, a host change to the device, format, usage, alpha/color/tone settings or allowed view formats invalidates pending and future Arc frames on that context. Closing Arc does not unconfigure the host's changed configuration. The device Arc created still belongs to Arc and is destroyed on close; a host that needs an independently usable device must supply its own. Reinstalling indistinguishable settings cannot be detected, and older browsers expose only Arc-managed ownership transfers.

sRGB `ImageData` with RGBA8 pixels uploads its original typed-array view through `GPUQueue.writeTexture`, including nonzero byte offsets and tightly packed, odd-width rows. This preserves straight-alpha bytes (including RGB when alpha is zero), needs no per-row padding or render-attachment usage, and makes no extra JS copy. Display-P3, floating-point pixels, bitmaps, video and canvases keep the browser's external-image conversion path. See the [WebGPU queue texture-write contract](https://www.w3.org/TR/webgpu/#dom-gpuqueue-writetexture).

HTML image uploads use `naturalWidth`/`naturalHeight`, video elements use the intrinsic video size, and `VideoFrame` uses its display size. Changing an element's layout width or height does not crop or enlarge the texture. Missing pixels and dimensions above the device limit are rejected. See the [WebGPU external-image dimensions](https://www.w3.org/TR/webgpu/#external-source-dimensions).

Both browser backends stage CPU RGBA8 and vertex streams into independent typed arrays. Large meshes (at least 32,768 float words on a little-endian host) use a bounded, 16 KiB Wasm scratch block; each chunk is copied out before the scratch is reused. The Wasm runtime can retain grown linear-memory pages. Smaller streams do not need linear-memory growth for this conversion. If the runtime cannot allocate scratch, large meshes use the same four-word path. Raw float words, including signed zero and NaN payloads, are preserved.

Run `./gradlew :arc-webgpu:wasmJsBrowserTest` for the Kotlin/Wasm contracts. The browser test checks real compute-to-raster pixels against CPU colors and counts color-staging allocations. Recording-device tests also check device limits, frame boundaries, exact submitted constant words and canvas ownership.

This module launches Chrome with `--headless --enable-gpu`, keeping the browser's normal adapter selection. Karma's stock ChromeHeadless launcher appends `--disable-gpu`: Chrome can still report an adapter, then abort a real canvas readback in `GPUBuffer.mapAsync`. The Arc launcher also uses an ephemeral debugging port; it does not change other modules or skip GPU assertions.

On a **headless Linux runner without a usable native presentation driver**, opt in to Chromium's bundled SwiftShader:

```sh
ARC_WEBGPU_SOFTWARE=1 ./gradlew :arc-webgpu:wasmJsBrowserTest
```

Set the same environment variable to the string `1` in a CI job or another shell. Only this Linux test launcher selects both ANGLE and Vulkan SwiftShader when explicitly enabled. The draw, compute and pixel-readback checks remain the same.
