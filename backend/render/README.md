# Direct3D native regression tests

From the repository root, run `./gradlew checkNative` (Windows: `gradlew.bat checkNative`). This builds and runs the shared Direct3D, D3D11 and D3D12 C++ fixtures on the host. A GPU, Windows SDK and JNI headers are not required. These are CPU tests, not device, presentation or shader validation.

Use a host C++20 compiler with the GCC/Clang command-line interface, such as GCC, Apple Clang or MSYS2 UCRT64 MinGW GCC. By default the task uses `c++` on Unix or `g++` on Windows. Set `-Parc.nativeTests.compiler=/absolute/path/to/c++` to choose another executable. The existing `arc.d3d.compiler` setting and then `CXX` are fallbacks. Specify one executable, not shell flags or a cross-compiler for a different OS.

For one suite, use `:arc-d3d-common:checkNative`, `:arc-d3d11:checkNative` or `:arc-d3d12:checkNative`. Each `src/test/cpp/**/*Test.cpp` file is a standalone executable with a `main`; an assertion or nonzero exit fails the suite. Task names include the source name, for example `:arc-d3d11:runNativeBufferCopyTest`. Compilation tracks source files, headers, compiler version, flags and host; executables run on every check. Binaries live in each module's `build/native-tests`, separate from driver DLL resources.

This verification is opt-in. Kotlin consumers, publication tasks and the Windows-only `compileBridge` tasks do not depend on a host test compiler.

## Portable geometry queries

Before selecting triangle fans or packing a vertex layout, inspect the active `RenderContext.capabilities.geometry`:

```kotlin
val geometry = context.capabilities.geometry
val mode = if (geometry.triangleFans) DrawerMode.TRIANGLE_FAN else DrawerMode.TRIANGLES
val alignment = geometry.minVertexStrideAlignment
```

A triangle list fallback must expand the fan's indices or vertices; changing the enum alone is not equivalent. A binding's stride must be a positive multiple of the reported alignment, within the maximum stride, and satisfy its individual attribute requirements. Direct3D does not support triangle fans. The Vulkan backend reports the selected device's portability limits; conformant devices and OpenGL/GLES expose byte-granular strides. In addition, `linePolygonMode` and `pointPolygonMode` describe the two non-filled raster modes separately; `nonSolidFill` continues to mean both are available.
