# OpenGL and OpenGL ES driver tests

The two desktop backend test tasks compile the same contracts against their own LWJGL bindings. They create short-lived EGL pbuffers, not a game window. Set `ARC_TEST_EGL=true` to opt in on a machine with EGL and an OpenGL 4.1 core or OpenGL ES 3 context. Unsupported contexts are reported as skipped, not as passing.

On headless Linux with Mesa:

```sh
ARC_TEST_EGL=true EGL_PLATFORM=surfaceless ./gradlew :arc-opengl:desktopTest :arc-opengles:desktopTest
```

To include the native staging allocation check, set `JAVA_TOOL_OPTIONS=-Dorg.lwjgl.util.DebugAllocator=true` as well. This enables LWJGL's live allocation report in the test JVM; it does not measure video memory or frame rate.
