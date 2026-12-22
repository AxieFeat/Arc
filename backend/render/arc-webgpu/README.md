# WebGPU canvas frames

Await `webGPU(canvas, program, lost)`, then bracket each group of `triangles` calls with `begin()` and `end()`. The renderer rejects nested frames and commands outside a frame. Empty vertex or instance ranges record no draw, allocate no uniform slot and do not write scene data. Closing an open frame discards it instead of submitting it.

Scene constants occupy four float32 words. Consecutive identical scenes need no new bind; up to eight recently used scenes can reuse their existing uniforms within a frame. An encoded draw's constants remain unchanged until submission even when later draws use different values. Reusing the same slots in a subsequent frame avoids unchanged uploads, but still binds the scene for the new render pass. Geometry, images and the caller's shader/constant arrays are not modified. The renderer retains the uploaded GPU resources, not the source image or temporary vertex and color arrays. Closing detaches device error/abort listeners and destroys that renderer's own device.

When many different scenes are live, their constants use aligned dynamic offsets in shared uniform buffers. Pages grow from one slot to at most 64; each page needs one bind group. The first two distinct scenes need only 16 bytes each. Further slots include the device's required alignment padding, trading requested buffer capacity for fewer native GPU objects.

The renderer starts from slot zero each frame. It retains capacity for the largest number of slot misses in **one** frame (at worst, that frame's nonempty draw count), including spare slots in the last page. It does not keep a map of all colors used over the renderer's lifetime. A one-off large frame can retain its peak capacity until close. Later frames may rewrite slots: scene writes and render submissions are ordered on the same GPU queue, and live pages are never destroyed when advancing to the next frame.

HTML image uploads use `naturalWidth`/`naturalHeight`, video elements use the intrinsic video size, and `VideoFrame` uses its display size. Changing an element's layout width or height does not crop or enlarge the texture. Missing pixels and dimensions above the device limit are rejected. See the [WebGPU external-image dimensions](https://www.w3.org/TR/webgpu/#external-source-dimensions).

Run `./gradlew :arc-webgpu:wasmJsBrowserTest` for the Kotlin/Wasm contracts. The recording-device tests check frame boundaries, exact submitted constant words and canvas ownership independently of a hardware GPU.
