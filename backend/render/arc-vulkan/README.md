# Arc Vulkan

The desktop backend requires Vulkan 1.1, a window driver with Vulkan surface support and `VK_KHR_swapchain`.
The device must support RGBA8 rendering, a depth/stencil attachment and a blit to the swapchain.

Devices advertising `VK_KHR_portability_subset` (such as MoltenVK) report their own
[vertex stride alignment](https://docs.vulkan.org/refpages/latest/refpages/source/VkPhysicalDevicePortabilitySubsetPropertiesKHR.html)
and [triangle fan and point polygon support](https://docs.vulkan.org/refpages/latest/refpages/source/VkPhysicalDevicePortabilitySubsetFeaturesKHR.html).
Arc enables the two features independently. It rejects unsupported fans, point rasterization or
misaligned active streams before native pipeline creation. A device can support wireframe without
supporting point polygons. Pad records to the reported stride alignment, and use a triangle list
when fans are unavailable. These checks do not imply support for other optional subset features.
Conformant Vulkan devices keep the ordinary rules.

## Run the demo

```powershell
.\gradlew.bat :arc-demo:runDemo "-Parc.window=glfw" "-Parc.application=vulkan"
```

Add `"-Parc.demo.frames=24"` to hide the window and exit after 24 frames. The default backend is OpenGL.

## Use in a desktop application

Add `implementation(projects.arcVulkan)` to the desktop dependencies. Register the backend once before looking up the application.

```kotlin
import arc.Application
import arc.ArcObjectProvider
import arc.vk.Vulkan

fun main() {
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    Vulkan.preload()

    val application = Application.find()
    application.init()
    try {
        val context = application.renderContext
        while (!application.window.shouldClose()) {
            context.beginFrame()
            context.clearTarget(0.1f, 0.2f, 0.3f, 1f, depth = true)
            context.endFrame()
        }
    } finally {
        application.close()
    }
}
```

`Vulkan.preload()` selects the default GLFW driver from the runtime classpath. To supply a different
window driver, exclude the `arc-glfw` runtime dependency and configure the pair explicitly before
`Application.find()`. The window driver must support `VulkanSurfaceRequest` and provide a `VulkanWindow`.

```kotlin
ArcRuntime.configure {
    window(myWindowDriver)
    graphics(Vulkan)
}
```

Arc requests the window's instance extensions before creating the Vulkan instance. The adapter creates
the surface, and the graphics driver releases it after the swapchain and before the instance.

Use the render thread for GPU operations. Call `cleanup()` when a resource is no longer needed.
Vulkan defers native destruction until submitted draws finish. After reinitialization, recreate resources
for the new `resourceGeneration`. Screenshots read the last presented frame. Completing a capture
makes that submission available for buffer reuse, even if a newer frame is already recording; it
does not make the newer frame readable. GPU timers poll the submitted frame's fence without
blocking, so results remain available when rendering stops after the last submission.

## Shaders and capabilities

The backend compiles Arc's GLSL vertex and fragment shaders to SPIR-V with shaderc. Runtime graphics,
compute and procedural programs share a compiler for one device lifetime, with separate immutable
options for the Vulkan 1.1 graphics and Vulkan 1.2 procedural profiles. Generic compute retains
shaderc's defaults. Loading only precompiled SPIR-V does not initialize shaderc.
Keep the engine's symmetric clip volume and lower-left viewport origin. The backend converts depth and
flips the image on presentation. Declare vertex inputs in vertex format order with explicit locations.

Use one declaration per named uniform. Supported types are `bool`, `int`, `float`, `vec2`, `vec3`, `vec4`,
`mat3`, `mat4` and `sampler2D`. The backend selects push constants or a dynamic uniform buffer according
to the device limit. Use named `std140` uniform blocks for structured data. Arc assigns descriptor bindings.
Macro-generated declarations and arbitrary Vulkan descriptor layouts are outside this GLSL subset.

Submitting the same named values repeatedly reuses the already recorded graphics push constants or the
current frame's immutable dynamic-buffer slice. Comparison uses raw component bits: signed zero and
NaN payloads are not collapsed. Earlier draws keep their original values. A new command buffer, a
different program with push constants, raw command access or an intervening compute push forces a
fresh graphics push when needed. Reacquire `VulkanAccess.command` for each immediate external recording
block; never keep it across frames, Arc draws or compute dispatches. A compute pipeline also reuses an
unchanged constants array by value. Callers may mutate or replace their array after `dispatch` returns.

When a compute kernel reads the same initialized storage image through both a sampler and a storage binding,
both descriptors use the same image layout. Binding order does not matter. This does not synchronize reads and
writes between invocations of the kernel; use separate source and destination images for ping-pong updates.

Check `renderContext.capabilities` for texture limits, non-solid polygon modes and logic operations.
The current Vulkan targets are single-sampled. Sample coverage, sample masks and dynamic clip distances
are unavailable. Requesting an unsupported raster state throws before changing the current state.

A `READBACK` buffer's `readInto(destination, sourceOffset, destinationOffset, bytes)` waits for the
submitted copy, then reads mapped Vulkan memory directly into the caller's array. Use it when polling
many ranges into the same allocation; `read()` still returns a fresh array. The repeated-read fixture
checks 128 one-KiB intervals and untouched guards without a temporary payload array. On noncoherent
heaps, only the requested allocation-relative range is invalidated, with VMA handling atom alignment.

## Migrating shared rendering code

- Use resource objects directly. Native IDs and numeric primitive constants have left the shared API.
- Submit quads as two triangles with `DrawerMode.TRIANGLES`.
- Use `setBlend(BlendState.STRAIGHT_ALPHA)` or a custom `BlendState` for blending.
- Use `clear(color = true, depth = true, stencil = false)` to select attachments.
- Use `bindTexture(texture, unit)` and `bindTexture(null, unit)` to bind and unbind a texture.
- Supply RGBA8 dimensions to `Texture.raw(bytes, width, height)` and `TextureAtlas.raw(bytes, width, height)`.

## Tests

```powershell
.\gradlew.bat :arc-vulkan:desktopTest
.\gradlew.bat :arc-vulkan:desktopTest "-Parc.vulkan.test=true" "-Parc.vulkan.validation=true"
```

The first command tests host-side shader, buffer, vertex-layout and presentation logic without a GPU. The second checks rollback after a simulated
surface failure, renders to a hidden window, checks pixels, resizes and recreates the application.
With the default GLFW window driver, it needs a working display and the
[`VK_LAYER_KHRONOS_validation` layer](https://github.com/KhronosGroup/Vulkan-ValidationLayers).
Omit `"-Parc.vulkan.validation=true"` to run the GPU test without the layer.

On Linux, SDL's offscreen driver can run the same integration test without X11 or Wayland. It still creates a real Vulkan surface and swapchain, so the Vulkan implementation must expose `VK_EXT_headless_surface`. For example, with Mesa lavapipe and the Khronos validation layer installed:

```sh
SDL_VIDEO_DRIVER=offscreen \
VK_LAYER_ENABLES=VK_VALIDATION_FEATURE_ENABLE_SYNCHRONIZATION_VALIDATION_EXT \
./gradlew :arc-vulkan:desktopTest \
  -Parc.vulkan.test=true -Parc.vulkan.window=sdl -Parc.vulkan.validation=true
```

This checks GPU API usage and rendering correctness. A software driver's timings are not representative of hardware performance.

The named-uniform fixture repeats all eight numeric setter overloads over 132 draws, checks 33 sampled
colors across three submissions, and crosses the device's push-constant limit. On Mesa lavapipe the
same workload issued 33 rather than 132 dynamic uniform uploads (16,368 rather than 65,472 bytes) and
33 rather than 132 graphics descriptor binds. A separate small-uniform fixture interleaves program
switches, actual raw graphics pushes when interop is available, and compute writes. On the same host
the 96 draws required 21 Arc graphics pushes instead of 96, with the same 24 colors and three compute
readback words. These are counts of recorded driver calls, not GPU timings.

The compute-descriptor fixture records 96 dispatches in three submissions with repeated or alternating
storage buffers. Caching the compute bindings reduced pipeline binds from 96 to 3 and descriptor
binds from 96 to 24 on the same host. All 96 dispatches and 192 memory barriers remain. A separate
readback covers switching pipelines, switching buffers, and rebinding after raw Vulkan commands. Across
120 dispatches with repeated and changed inputs, Arc recorded 27 instead of 120 compute pushes, with
the same 30 output words, three interleaved graphics pushes and three deliberate foreign compute pushes.

A program reuses its last matching descriptor signature only within the same recording pool
generation. When signatures keep changing, it uses the regular table until a set repeats. Table
lookups on the same fixtures went from 132 to three for named uniforms, from 96 to 18 for alternating
graphics programs, and from 96 to 45 for compute. The native sets and recorded commands did not change.

Busy buffers queue partial uploads. Adjacent writes and edits inside the newest run share its copy;
scattered or backwards writes remain ordered. A single upload reserves only its requested size, and
subsequent small writes share staging pages that grow up to 4 KiB. A 38-write burst on the same host
used three staging allocations instead of 38, eight staging copies instead of 38, and 16 staging
barriers instead of 76, with 196 instead of 185 bytes of staging capacity. Five full readbacks for
each of dynamic and static memory also check gaps, overlaps, full replacement and cross-frame writes.

Alternating one- and two-sampler graphics programs for 96 draws produces the same 96 sampled colors
and 12 immutable descriptor sets. Each program owns a reusable lookup key: on this fixture, 96
scratch key/array pairs during drawing become zero, replaced by two keys allocated when the programs
are created. This count excludes the 12 immutable snapshots, which are still required.

Graphics pipelines are keyed by reflected shader inputs. Unused streams do not create a pipeline
variant, while participating bindings keep their actual stream indices, formats, offsets, strides and
input rates. If reflection cannot describe the interface safely, the full mesh layout is retained.
Nine mesh layouts across three shaders required seven native pipelines instead of 20, and seven
rather than 20 pipeline binds per submission. All 60 output colors matched across three submissions.
The same projection limits vertex-buffer use: the fixture resolved 11 instead of 32 buffer handles
and recorded seven instead of 20 vertex-buffer binds per submission. Unused streams are still
validated, but a pending upload waits for an actual reader and can be superseded without a GPU copy.
Sparse layouts keep their binding indices; activating a previously unused slot may need a new bind.

Vertex format support is queried on first use and retained only for that selected physical device.
Unsupported formats stay unsupported without a repeated query. The offscreen test run made four
instead of 52 native vertex format queries while creating the same 49 graphics pipelines and
recording the same 838 direct or indexed draw calls. This reduces pipeline setup calls, not the
number of draws or the cost of executing them on the GPU.

Scoped passes record only the first real change to each texture or sampler unit. Closing a nested
pass restores its parent's values, including unbound units. With 16 populated units, 24 passes and
64 draws, the test recorded 24 such changes instead of copying and restoring 744 map entries each.
The rendering thread allocated 28,384 rather than 103,136 bytes per warmed repetition on the test
host. All 192 sampled colors matched across three submissions.

The runtime compilation fixture builds 16 distinct Arc graphics programs. In three fresh JVMs per
version on the Linux test host, median program creation dropped from 1.88 s to 0.19 s. The same 32
native modules contained byte-identical SPIR-V (18,400 bytes), and all 16 output colors matched. This
measures shader loading, not rendering or steady-state FPS. In that comparison, 69 shaderc
results were compiled and released in both versions; compiler creations/releases went from 38 to one.

Explicit uniform blocks compare raw and writer updates by byte value. Unchanged bytes keep the published
buffer even when an earlier submission still reads it. Changed in-flight data gets its own immutable
buffer; idle buffers are updated in place starting at the first differing byte. Across 96 draws, the
mixed-update fixture required 16 instead of 96 uniform-buffer allocations and mapped writes (256
instead of 1,536 bytes), with 18 instead of 96 descriptor binds. A separate idle edit of the last byte
in a 16-byte block wrote one byte rather than 16. All 25 sampled colors matched on the Linux test host.


## Portable geometry queries

Before selecting triangle fans or packing a vertex layout, inspect the active `RenderContext.capabilities.geometry`:

```kotlin
val geometry = context.capabilities.geometry
val mode = if (geometry.triangleFans) DrawerMode.TRIANGLE_FAN else DrawerMode.TRIANGLES
val alignment = geometry.minVertexStrideAlignment
```

A triangle list fallback must expand the fan's indices or vertices; changing the enum alone is not equivalent. A binding's stride must be a positive multiple of the reported alignment, within the maximum stride, and satisfy its individual attribute requirements. Direct3D does not support triangle fans. The Vulkan backend reports the selected device's portability limits; conformant devices and OpenGL/GLES expose byte-granular strides. In addition, `linePolygonMode` and `pointPolygonMode` describe the two non-filled raster modes separately; `nonSolidFill` continues to mean both are available.
