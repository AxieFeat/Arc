# OpenGL and OpenGL ES driver tests

The two desktop backend test tasks compile the same contracts against their own LWJGL bindings. They create short-lived EGL pbuffers, not a game window. Set `ARC_TEST_EGL=true` to opt in on a machine with EGL and an OpenGL 4.1 core or OpenGL ES 3 context. Unsupported contexts are reported as skipped, not as passing.

On headless Linux with Mesa:

```sh
ARC_TEST_EGL=true EGL_PLATFORM=surfaceless ./gradlew :arc-opengl:desktopTest :arc-opengles:desktopTest
```

To include the native staging allocation check, set `JAVA_TOOL_OPTIONS=-Dorg.lwjgl.util.DebugAllocator=true` as well. This enables LWJGL's live allocation report in the test JVM; it does not measure video memory or frame rate.

## Vertex array cache

Each device keeps up to 256 vertex arrays. A cached draw rebinds its array even if the host bound another one; buffer names, byte offsets, index storage and vertex layout all participate in the lookup. Closing an Arc buffer invalidates only arrays that reference its native name.

To measure per-thread JVM heap allocation on a warmed HotSpot VM, add `JAVA_TOOL_OPTIONS=-Darc.tests.vaoAllocations=true` to the EGL test command. The probe alternates four actual draws (two instance offsets, with and without indices), disables rasterization and reports the lowest of five 4,096-draw samples after 16,384 warm-up draws per path. It checks the prevalidated native device path separately from public `Drawer.draw`, which also builds and validates commands. These are CPU heap bytes, not frame times or GPU memory.

## Ordinary uniform ownership

`shader.setUniform(name, value)` updates that shader's linked program, even when the host has a different program bound or no program bound. Optimized-out names are ignored. OpenGL 4.1, ARB separate shader objects, OpenGL ES 3.1 and EXT separate shader objects can write directly without a current-program query. Older contexts temporarily bind the receiver only when necessary and restore the host without running its Arc uniform providers. Active transform feedback is paused and resumed where supported.

A legacy driver cannot safely switch away from a delete-pending host program or from an executable whose relink failed. Switch the host to another program first. Arc rejects the inactive update rather than destroying the only remaining binding. On Mesa the ES 3.0 fallback can be exercised with `MESA_GLES_VERSION_OVERRIDE=3.0 MESA_EXTENSION_OVERRIDE=-GL_EXT_separate_shader_objects` in addition to the EGL test variables above.

`shader.unbind()` only removes that shader's current native binding. Closing a bound shader unbinds it before requesting deletion; closing a stale or already closed instance cannot deactivate its replacement. End or pause unpaused transform feedback before releasing its current program. Drivers may defer deletion while other native objects or contexts still reference the program. As for all scoped passes, do not delete objects saved by an open state snapshot.

`context.bindShader(shader)` publishes a successful shader selection, not an attempt. A failure before the native bind preserves the previous tracked program. If a provider fails after a native bind or selects another shader, the context reports the actual published selection without rerunning callbacks. Selecting `EmptyShaderInstance` asks the previously tracked shader to unbind itself; when Arc owns no current binding, it leaves an external program alone. Custom shader implementations are responsible for releasing only the native binding they own.

Shader binds validate all borrowed uniform buffers before publishing any change. During unpaused native transform feedback, Arc can reuse the actual active program but cannot switch to another one or overwrite its indexed uniform bindings. On regular binds the cached shader identity is only a hint: a repeated selection checks the actual current program before skipping the native bind. Uniform providers still run on each successful bind.

## Graphics buffer readback

A blocking read or successful `isReady` poll retires that copy's sync object; later reads and polls do not wait again until another copy is submitted. The regression uses real native fences, repeated polling, replacement copies and nonzero byte offsets. Each buffer remains confined to its owning device/context.

## Buffer transfers

On OpenGL 4.5 or with `ARB_direct_state_access`, Arc creates materialized buffer objects and allocates, uploads, copies and maps them by name. These operations do not query or change either raw host copy-target binding. The OpenGL 4.1 fallback and OpenGL ES keep querying the host's current binding, but do not temporarily rebind when it already matches.

The shared EGL regression uploads 4,096 full buffers, then issues an offset patch, a partial copy and a blocking read while the host exchanges its raw copy targets. It verifies source position, GPU bytes, both host bindings and their contents. Mesa's extension-only and legacy desktop paths can be exercised separately with `MESA_GL_VERSION_OVERRIDE=4.1`, then with `JAVA_TOOL_OPTIONS=-Dorg.lwjgl.opengl.extensionFilter=GL_ARB_direct_state_access` to hide the extension from LWJGL for the fallback test. These tests establish correctness, not a hardware timing or frame-rate result.

## GPU timestamps

Desktop OpenGL exposes `device.capabilities.timestamps` only with core 3.3 or ARB timer queries and a supported nonzero timestamp-counter width. `device.createGpuTimer(capacity)` owns a bounded FIFO of timestamp pairs. Surround work in the same frame and context with a successful `begin()` and `end()`; `begin()` returns false when every slot is pending. `poll()` only retrieves available pairs, returns nanoseconds, and never waits or finishes the GL queue. Independent timers can overlap, including inside the host’s own elapsed-time query. A bound raw query-result buffer is restored unchanged.

Close the timer on its creating render thread. Releasing the active device also closes its outstanding timers. OpenGL ES timestamp capability is unchanged; desktop results do not imply support for ES disjoint timer queries.

The [OpenGL 4.1 core specification, §6.1.7](https://registry.khronos.org/OpenGL/specs/gl/glspec41.core.pdf#page=345) guarantees that when the end timestamp is available, all earlier timestamp queries are available. Arc therefore tests just the end of the oldest pair before reading either counter.

Use `JAVA_TOOL_OPTIONS=-Darc.tests.timerAllocations=true` with the EGL command to check warmed JVM heap allocation for completed results. The probe retains each nullable duration, so one boxed number per sample is allowed; native query reads should not construct additional NIO views. It takes the lowest of five 1,024-interval batches after nine warm-up batches and only waits for completion outside the measured region. Optionally add `-XX:-DoEscapeAnalysis` on HotSpot to expose temporary objects that a monomorphic microbenchmark could otherwise eliminate.

## Caller-owned buffer readback

`buffer.readInto(output, sourceOffset, destinationOffset, bytes)` waits for the same submitted copy as `read` and writes only the selected destination interval. `range.readInto` uses source offsets relative to the borrowed slice. An empty valid request does not wait, invalid requests do not change output, and a failed native transfer invalidates the selected output bytes. GL/GLES copy directly from mapped storage into the caller's array; other drivers without a direct override can still use the compatible default.

With `JAVA_TOOL_OPTIONS=-Darc.tests.readbackAllocations=true`, the shared EGL check compares copying an allocating read to filling the same reusable array. It measures the lowest of three warmed 1,024-read batches on a completed 4 KiB GPU range, checks the bytes, and does not infer a GPU throughput or frame-rate improvement from JVM allocation counts.

The desktop GL/GLES readers copy a validated, nonzero mapped address directly to the selected array interval. They never retain that address, never unmap a failed mapping, and unmap once even if copying throws. Third-party transfer adapters that already implement the original map/unmap interface keep the checked mapped-view fallback.

The binding-based GL/GLES transfer path reads the current host binding on every operation through a zero-initialized stack integer. It never trusts a cached external binding. The warmed allocation probe also guards against per-read native buffer views on the caller-owned path.
