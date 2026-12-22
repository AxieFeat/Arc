# Direct3D native regression tests

From the repository root, run `./gradlew checkNative` (Windows: `gradlew.bat checkNative`). This builds and runs the shared Direct3D, D3D11 and D3D12 C++ fixtures on the host. A GPU, Windows SDK and JNI headers are not required. These are CPU tests, not device, presentation or shader validation.

Use a host C++20 compiler with the GCC/Clang command-line interface, such as GCC, Apple Clang or MSYS2 UCRT64 MinGW GCC. By default the task uses `c++` on Unix or `g++` on Windows. Set `-Parc.nativeTests.compiler=/absolute/path/to/c++` to choose another executable. The existing `arc.d3d.compiler` setting and then `CXX` are fallbacks. Specify one executable, not shell flags or a cross-compiler for a different OS.

For one suite, use `:arc-d3d-common:checkNative`, `:arc-d3d11:checkNative` or `:arc-d3d12:checkNative`. Each `src/test/cpp/**/*Test.cpp` file is a standalone executable with a `main`; an assertion or nonzero exit fails the suite. Task names include the source name, for example `:arc-d3d11:runNativeBufferCopyTest`. Compilation tracks source files, headers, compiler version, flags and host; executables run on every check. Binaries live in each module's `build/native-tests`, separate from driver DLL resources.

This verification is opt-in. Kotlin consumers, publication tasks and the Windows-only `compileBridge` tasks do not depend on a host test compiler.
