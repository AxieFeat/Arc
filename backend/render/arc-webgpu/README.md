# WebGPU canvas frames

Await `webGPU(canvas, program, lost)`, then bracket each group of `triangles` calls with `begin()` and `end()`. The renderer rejects nested frames and commands outside a frame. Empty vertex or instance ranges record no draw, allocate no uniform slot and do not write scene data. Closing an open frame discards it instead of submitting it.

Scene constants occupy four float32 words. Consecutive identical scenes need no new bind; up to eight recently used scenes can reuse their existing uniforms within a frame. An encoded draw's constants remain unchanged until submission even when later draws use different values. Reusing the same slots in a subsequent frame avoids unchanged uploads, but still binds the scene for the new render pass. Geometry, images and the caller's shader/constant arrays are not modified. The renderer retains the uploaded GPU resources, not the source image or temporary vertex and color arrays. Closing detaches device error/abort listeners and destroys that renderer's own device.

Run `./gradlew :arc-webgpu:wasmJsBrowserTest` for the Kotlin/Wasm contracts. The recording-device tests check frame boundaries, exact submitted constant words and canvas ownership independently of a hardware GPU.
