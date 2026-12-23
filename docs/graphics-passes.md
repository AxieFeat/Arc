# Scoped graphics, targets and streaming migration

The public additions live in `arc.graphics`; they contain no UI types. `RenderContext.capabilities` reports scoped passes, scissor, typed state, render targets and stencil-mask support. Legacy implementations inherit explicit unsupported operations. The desktop Vulkan driver implements scoped restoration, typed state and offscreen targets. Check the current device capabilities before requesting optional formats or sample counts.

```kotlin
import arc.graphics.BlendState
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.PixelRect

context.beginScopedPass(textureUnits = setOf(0)).use {
    context.setBlend(BlendState.PREMULTIPLIED_ALPHA)
    context.setDepth(DepthState())
    context.setCull(CullMode.NONE)
    context.setScissor(PixelRect(20, 30, 100, 50))
    // Draw without clearing or presenting.
}
```

Pixel rectangles use lower-left render-target pixels. Zero width or height rejects every fragment. Scoped passes close on the creating thread in reverse creation order; repeated close is harmless. They snapshot native state once at entry, allowing an application to mix existing Arc operations and raw graphics calls without a stale software state cache. Draw calls do not query the state. A null texture-unit set captures all units; a supplied set declares every unit the pass may modify, while also preserving the previously active unit. This declaration materially reduces driver queries. Arc's ordinary texture binding uses unit zero.

The OpenGL implementation restores draw/read targets, renderbuffer, program, VAO, array/element/uniform/pixel buffers, indexed uniform ranges, texture targets/samplers, active texture, viewport/scissor, blending, depth/cull/color writes, front/back stencil, polygon/rasterizer-discard/logic/sample/clip-distance state and relevant upload pixel-store state, including when the body throws. Resource object contents (uniform values, texture data and deleted resources) are not rolled back. Do not resize/delete resources referenced by an open snapshot. The context and resources remain thread/context bound.


### Indexed GL state and allocation checks

A scope preserves each supported draw buffer's blend enable and color write mask, plus separate RGB/alpha blend factors and equations when supported. Desktop GL supports indexed blend equations/factors through GL 4.0 or `ARB_draw_buffers_blend`; ES uses 3.2, `EXT_draw_buffers_indexed` or `OES_draw_buffers_indexed`. Earlier contexts preserve the global blend state they actually expose.

Viewport arrays are captured through GL 4.1/`ARB_viewport_array` or the ES `OES_viewport_array`/`NV_viewport_array` extensions. Fractional viewport coordinates, per-index depth ranges, scissor boxes and scissor enables are not flattened into viewport zero. Without viewport arrays the same pass uses the ordinary single-viewport queries. Neither behavior requires an opt-in.

Both backends query all indexed uniform-buffer *names*, but read a start and size only for a bound name. An empty binding is still cleared on restore, even when the pass used that slot. For textures, declare the units that the pass can change rather than capturing every combined unit unnecessarily.

To measure managed heap allocation per pass on a Linux host with Mesa/EGL and a HotSpot JVM:

```sh
ARC_TEST_EGL=true EGL_PLATFORM=surfaceless JAVA_TOOL_OPTIONS="-Darc.tests.passAllocations=true" \
  ./gradlew :arc-opengl:desktopTest --tests arc.gltest.ScopedPassAllocationTest \
            :arc-opengles:desktopTest --tests arc.gltest.ScopedPassAllocationTest --info
```

The benchmark prints active-only, three-unit and all-unit results together with the device's actual slot limits. These are JVM heap bytes, not GPU memory or frame rate.

`createRenderTarget(width, height, depthStencil)` creates owned RGBA8 storage and optionally a packed depth/stencil attachment. `colorTexture` is a borrowed attachment view; its cleanup does not delete the target. Resize requires an unbound target and discards contents; dimensions and attachment storage change together. Close the target before destroying its context when possible. `bindTarget` never clears. `clearTarget` is explicit, respects scissor/write masks and uses depth 1/stencil 0 when requested. Stencil masks require ownership of their target/bits; do not clear an application's stencil to implement an overlay.

For a cube `TextureDescription`, select renderable faces by direction instead of numeric slots. Each view is allocated on first use and owned by the `RenderTexture`. This is a set of independently renderable views, not a sampled native cube map.

```kotlin
val description = TextureDescription(Attachment(256, 256), levels = 2, cube = true)
RenderTexture(context.device, description).use { cube ->
    val face = cube.cubeFace(CubeMapFace.NEGATIVE_Y, mip = 1)
    context.renderTo(face) {
        clearTarget(0f, 0f, 0f, 1f, depth = true)
        // Draw the negative-Y view at 128 by 128.
    }
}
```

Reading a multisampled target's color or depth attachment resolves all its owned color, depth and stencil data once after drawing. On GL and GLES this covers the whole target even if viewport zero is clipped or the host disabled color reads on the exposed draw framebuffer. Arc restores that framebuffer's read selector, the host's framebuffer bindings and the original scissor enable without touching other viewports. On GL 4.5 or `ARB_direct_state_access`, the named blit leaves the active draw framebuffer bound throughout.

`createSampler`/`bindSampler` separate filtering from borrowed texture parameters. Texture binding no longer forces nearest filtering on every bind; existing callers needing nearest filtering should bind a nearest sampler explicitly. `createRgbaTexture` copies top-row-first, tightly packed RGBA8 bytes, restores upload bindings/pixel-store state and releases temporary native upload memory. Returned textures are owned. `OpenGL.currentRenderContext()` supplies neutral services for an externally owned current context after `GL.createCapabilities`; polling/presentation remain with that host.

`DrawBuffer.bufferSize` retains its legacy allocation unit (four bytes), rather than pretending to count vertices. `activeBytes` is initialized vertex count times stride. Native buffers finalize only pending vertices, support empty/repeated builds, have per-instance scratch and idempotent cleanup. OpenGL/GLES vertex uploads honor input position/limit, upload active bytes, grow capacity, preserve the prior binding and orphan storage before writes. No unsynchronized in-flight overwrite or retained CPU buffer pointer is used. Uniform locations are cached after shader linking.

### Immediate vertex uploads

Legacy `VertexBuffer` and `VertexArrayBuffer` on desktop GL and GLES freeze their source layout at creation. Rewriting the buffer reuses that layout; edits to the source builder do not change the mesh. The buffer initializes exactly `vertices * stride` bytes starting at the source position. A full allocation is defined in one call; a shorter rewrite keeps its spare capacity and initializes only its active prefix. Padding does not bind a shader input, although its declaration still occupies a layout location.

Creating an array on GLES or older GL preserves the host VAO and array-buffer binding without querying unrelated render state. OpenGL 4.5 or [ARB direct state access](https://registry.khronos.org/OpenGL/extensions/ARB/ARB_direct_state_access.txt) can populate the buffer without binding it. Direct VAO setup also requires separate attribute bindings (GL 4.3 or `ARB_vertex_attrib_binding`) and uses the portable 2,048-byte interleaved stride range; larger valid layouts retain bound setup. These named operations do not change the host's active VAO/VBO. For raw GL interop, inspect the effective stride with `VERTEX_BINDING_STRIDE` for the attribute's binding on separate-format VAOs; the legacy pointer-stride query does not describe that layout.

To measure heap allocation during an actual creation and release, use `ARC_TEST_EGL=true`, `EGL_PLATFORM=surfaceless`, and `JAVA_TOOL_OPTIONS="-Darc.tests.vertexUploads=true"` with the desktop test tasks above and `--tests arc.gltest.VertexUploadAllocationTest`. This measures JVM bytes per upload, not GPU instruction count, throughput or frame time.

### Instanced draw ranges

`firstInstance` selects the first record relative to the instance buffer view; the view's own byte offset is still respected. OpenGL 4.2/[ARB base instance](https://registry.khronos.org/OpenGL/extensions/ARB/ARB_base_instance.txt) and GLES with [EXT base instance](https://registry.khronos.org/OpenGL/extensions/EXT/EXT_base_instance.txt) submit that record index with each draw, so changing only `firstInstance` reuses the same VAO. GL 4.1 without the extension and plain GLES 3.0 still work by offsetting the instance attribute pointers. Neither path adds `firstInstance` to GLSL `gl_InstanceID`, which starts at zero for each draw. Pass an explicit shader parameter if a shader needs the absolute record number on every backend; a native base-instance built-in is not portable across the pointer-offset fallback.

Legacy `FrameBuffer.render` now composites to the default target without an implicit color/depth clear, then restores prior state. Callers that depended on a clear must clear explicitly. Its geometry/sampler now belong to the framebuffer instance and release on cleanup; reported attachment dimensions follow resize. New integrations should prefer the scoped `RenderTarget` contract.

## Reproduction

Baseline was recorded at `419619a2ec7147e76d9b696af823d0ecdeb3e684`, branch `dev`; untracked `.idea/` and `backend/render/arc-vulkan/src/main/kotlin/arc/vk/vk.kt` were preserved. A forced offline compile of core/common/OpenGL/font-core/input-core passed with all 29 tasks executed. Empty font/input-core scripts receive their Arc dependency from `arc-extensions/build.gradle.kts`.

```powershell
.\gradlew.bat :arc-opengl:graphicsRegression :arc-opengles:compileKotlin --offline --no-daemon --console=plain
```

Verified on Windows 11/JDK 21.0.10/Gradle 9.6.1/Kotlin 2.4.10, OpenGL 4.1.0 NVIDIA 617.42/RTX 4060 Ti. The hidden GPU check validates active-byte readback, exceptional native state restoration, scene preservation, empty scissor, exact stencil-mask pixels, resize and cleanup. Full all-unit snapshots cost about 2 ms in an early 100-sample run; declared unit zero reduced that cost. These microtimings are environment dependent and are not a UI throughput result. The newer [desktop scenarios](roadmap/slices/README.md) include GLES via ANGLE, OpenGL and Vulkan. Pixzel's companion graphics fixture additionally verifies two unshared OpenGL contexts with colliding resource IDs.

## Context generations

`RenderContext.resourceGeneration` is a live opaque context identity; `ContextResource.resourceGeneration` is the generation captured when a GPU wrapper was created. Zero means no current tracked context (or, for third-party resource implementations, no generation support). OpenGL/GLES identify the installed LWJGL capabilities object. Hosts must make their context current and install its capabilities; on context loss/destruction they must clear capabilities. Arc's Application close does so. Physical reset detection and reset notifications remain host responsibilities.

Owned targets, textures, samplers, vertex/vertex-array/uniform buffers and shader programs reject operations in a different or missing context. Cleanup remains idempotent and releases CPU state, but skips native deletion if the original context is not current. This prevents an old numeric name from deleting an unrelated object in a new, unshared context. Destruction of the old native context reclaims skipped native allocations. An open scoped pass cannot span a context replacement: close reports the change and discards the stale snapshot without issuing restoration calls. Close and cleanup still require their creating thread.

Generation identity is not a platform GPU-reset event stream and does not recreate application resources. After a real reset, reopen the rendering session and rebuild owned resources from bounded CPU sources; borrowed resources require the application's explicit restoration hook.

For multiple still-live contexts, make the desired native context current and reinstall its **original** LWJGL capabilities object. Returning A → B → A resumes A's existing `GraphicsDevice`, buffers, shader/texture tracking, capabilities, cached VAOs and scoped-pass stack. Resources and passes remain bound to their creating render thread. Independent contexts on different threads may hold passes concurrently; nested passes on one context must still close in reverse order. Raw numeric names from unshared contexts may collide.

Externally hosted desktop integrations can use `OpenGL.currentRenderContext()` or `OpenGLES.currentRenderContext()`. Before destroying a hosted context, close its application-owned resources and passes, make it current on its render thread, then call `OpenGL.releaseCurrentRenderContext()` or `OpenGLES.releaseCurrentRenderContext()`. Arc releases its device buffers/cached VAOs and retires only that identity. It neither destroys the host window/context nor clears the host's LWJGL capabilities. Arc-owned applications perform release on close. A later use of the same capabilities starts a fresh generation. The registry uses weak capabilities keys and removes them explicitly on release; garbage collection is not a substitute for releasing native resources.

`RasterState()` selects filled triangles and disables inherited rasterizer discard, color logic operations, sample coverage/masks and user clip distances. OpenGL snapshots/restores those enables, polygon mode, logic operation, sample coverage values/masks and polygon offset. Core contexts can report one polygon mode; compatibility contexts can report separate front/back values. GLES supports filled polygons, discard and its coverage/mask subset, and rejects unsupported requests. These controls allow an overlay to render even when the application was drawing wireframes or discarding primitives. `RenderCapabilities.maxTextureDimension` reports the actual current-device dimension limit when a context is available and refreshes on generation change.

## Preparing instanced geometry

Use `mesh.layout.withInstances(instances.format)` for automatic locations. The ordinary draw path uses this overload. Each mesh layout retains only its most recent immutable format snapshot and the associated prepared layout; alternate meshes do not evict each other's entries. Editing a stock format invalidates its snapshot. Formats with externally mutable elements, other implementations without the snapshot capability, and explicit location maps still resolve the layout normally. Buffer ownership, active ranges and device limits are checked at draw time.

`./gradlew :arc-samples:benchmarkVertexLayout` reports per-thread JVM bytes for 100,000 prepared commands per round across two alternating meshes, in addition to the explicit-binding comparison. This probe includes the command object and does not render.

Pipeline layout keys compute their structural hash when the immutable snapshot is created. The same probe also times 2,000,000 JVM map lookups per round with retained layouts and independently constructed equal layouts. A matching hash never substitutes for structural equality. The timings are CPU work, not GPU throughput.

Each binding also snapshots its highest attribute location, largest relative byte offset and required alignment. Every draw still checks those bounds against the current device limits and actual buffer offset, and validates generation, ownership, stride and initialized ranges. The benchmark includes warmed CPU thread time for validating one-attribute draws and eight-attribute instanced draws with initialized buffers.

## Nonblocking GPU measurements

A backend with GPU timestamps can allocate a bounded timer, then run ordinary
render commands in a scoped interval. The scope still executes when the timer
has no free timestamp pair, so instrumentation never drops a frame.

```kotlin
import arc.graphics.measure

device.createGpuTimer(capacity = 8).use { timer ->
    // Inside each drawable frame:
    timer.measure {
        renderer.render(camera) {
            // Draw the scene.
        }
    }
    val completeNanoseconds = timer.poll()
}
```

In a real application keep the timer across frames and poll its completed FIFO
without blocking. Timings are GPU timestamp intervals, not CPU submission time.
Read the capability before creating a timer; desktop OpenGL and Vulkan
provide native implementations, ordinary GLES does not claim support here.

## Reusing readback storage

For repeated GPU downloads, keep the same output byte array and read into a
specific interval rather than allocating a new array for every copy.

```kotlin
val output = ByteArray(4096)
// After the copy's frame has been submitted:
readback.readInto(output, sourceOffset = 0, destinationOffset = 0, bytes = output.size)
```

Source offsets are relative to the buffer or range being read. Destination
offset and byte count are checked before waiting or writing; the rest of the
array is unchanged. Empty requests validate but never wait. Native transfer
failure invalidates the requested output interval. GL, GLES, Vulkan and
Direct3D support direct caller-owned readback on their respective native
backends; other implementations can use the source-compatible fallback.
