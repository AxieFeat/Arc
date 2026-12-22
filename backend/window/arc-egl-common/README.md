# EGL context ownership

`arc.window.egl.EglContext` creates an unshared OpenGL ES 3 context. The GLFW and SDL EGL adapters supply a **borrowed native window**. A headless client can instead create a fixed-size pbuffer for rendering and pixel readback. A pbuffer is not an Arc `Window`: it has no events, resize or presentation.

On a standalone render thread with no pre-existing LWJGL capabilities:

```kotlin
EglContext().use { context ->
    context.createOffscreen(256, 256)
    GLES.createCapabilities()
    try {
        // Render, read pixels, and release GLES resources before leaving this scope.
    } finally {
        GLES.setCapabilities(null)
    }
}
```

- Create, use and close each instance on its creating thread. `create` and `createOffscreen` make the new GLES context current. The instance is single-use; a failed native initialization rolls back and closes it. `close` is idempotent.
- To return to a different live context, call `makeCurrent()` **and** install the saved `GLES` capabilities for that context. Unshared contexts do not share textures, programs or other GL objects. Closing an inactive context leaves the current one alone; closing a current context detaches it, it does not select a replacement.
- The default EGL display is shared across Arc contexts, including contexts created on different threads. Arc terminates a display it initialized after its last owner closes. If another host initializes the display before Arc, Arc borrows it: the host must keep it alive until all Arc users have finished. Do not initialize/terminate it concurrently outside this ownership agreement.
- `isVsync` requests a window swap interval, subject to compositor/driver limits. Changing it preserves the caller's EGL binding, including separate draw/read surfaces. On a pbuffer it does not schedule any presentation. Window `resize` is a size notification for an **already resized native window**, not a command to resize that window; an out-of-date ANGLE swapchain may need one present to adopt the new size.

The native tests use an unused default EGL display with an RGBA8/D24S8 GLES 3 pbuffer configuration. On display-less Linux with Mesa: `EGL_PLATFORM=surfaceless ./gradlew :arc-egl-common:desktopTest`. Unsupported hosts skip the EGL-specific cases; a failure after a usable configuration was selected is not hidden.
