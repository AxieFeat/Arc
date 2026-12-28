# Introduce a private Java 25 FFM boundary for desktop EGL

Base: `dc2f33e403b7774ec52372ab90e26dccca10473c`.

## Motivation and scope

The existing EGL window invokes its JNI bridge only on macOS, where ANGLE
needs a window-owned CAMetalLayer. Windows and Linux already obtain native
window handles directly from GLFW. This slice changes that single boundary,
not the rendering stack, window provider, D3D, LWJGL or any non-desktop
source set. The established static JVM method remains
`NativeEGLBridge.getNativeLayer(long): long`.

The new native contract is a versioned C symbol with native-width unsigned
integer parameters and return. The FFM descriptor selects the integer
layout from the actual JVM pointer width. The 32-bit conversion rejects
truncation and explicitly zero-extends the result; the 64-bit path retains
the input bits. No FFM carrier type enters the established public method.
The downcall is performed during window creation, never in the render loop.

The macOS implementation checks the first thread and null result, owns
no Cocoa view or window, and returns a layer borrowed from the content
view. Objective-C exceptions are contained at the C boundary. Arbitrary
non-null pointers cannot be safely validated by dereferencing them; the
caller must supply a live GLFW-owned NSWindow pointer. Linux and Windows
preserve the complete original identity behavior without native loading.

The binding owns a shared arena, closes it on failed lookup, and retains
the successful macOS binding for the JVM lifetime. An incompatible or
missing symbol is an error, never a fallback to the historical JNI blob.
The native-access permission is checked before performing a restricted
FFM operation. Only the relevant application/test fork is configured for
native access.

## Packaging and verification design

The source-controlled macOS build uses Clang and an explicit Xcode SDK to
produce one universal arm64/x86_64 dylib under the owner's build directory.
The module stages it as a generated desktop resource. Normal Windows/Linux
local compilation needs no macOS SDK or generated binary. Full publication
and explicit cross-platform staging reject a missing native payload.

The former checked-in JNI files are not changed and are no longer selected.
The normal loader uses the generated resource, extracts it to a process-lived
temporary file and resolves the versioned symbol; only developers can
explicitly select another absolute path. It cleans up a failed extraction
and reports invalid paths and missing native access.

The macOS CI lane is tied to the exact checked source and uses a separate
local Maven repository, no publishing credentials. It verifies both slices
and the exported C symbol in each, and compares the physical local Maven
JAR entry against the built library. The manual full-publication flow
downloads that exact reviewed artifact. The existing staged verification
checks exact embedded bytes, not a file name or declared coordinate alone.
Historical sources without this ABI marker keep their prior verification
scope. No external publication was invoked for this change.

## Validation status

The following source checks were executed: staged-publication JavaScript
and its test syntax via Node, shell syntax of the staging script via Bash,
and Git whitespace checks. The installed JDK 25 source archive confirms the
native-access status API and the checked Path/Arena library lookup contract.
No Gradle/JDK execution, native compilation,
live window, GPU or remote workflow was started for this source pass.
The local Python environment did not contain a YAML parser; the workflow
was reviewed as source, not claimed parser-validated.

Added controls awaiting execution:

- Actual positive C ABI stub, zero/high-bit word round trips and stale
  binding rejection.
- Missing/relative path, non-library input, incompatible symbol and
  subsequent valid load controls.
- First-thread/null macOS contract, Windows/Linux identity with no native
  load, supported OS/architecture gates and unsigned 32-bit conversion.
- Separate Java process with no native-access grant and strict denial.
- Actual packaged Cocoa dylib load and invalid-input/off-main-thread
  checks on macOS, without GPU or window creation.
- Optional independent Cocoa GLFW window smoke on a macOS graphical
  session, then a real ANGLE/EGL demo for end-to-end rendering.
- Local Maven staged-JAR positive and negative exact-byte checks.

The commands and consumer flags are documented in
[the Russian EGL migration guide](../docs/panama-egl_ru.md).
No actual desktop test result, Xcode build, Apple architecture execution,
ANGLE installation or framebuffer result is established by this audit.
Both physical producer artifacts and the consumer behavior need real
qualification before merging to the active development branch.
