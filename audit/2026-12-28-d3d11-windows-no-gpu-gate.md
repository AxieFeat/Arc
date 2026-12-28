# Add an independent Windows Direct3D 11 no-GPU qualification gate

## Scope and verification boundary

The feature candidate at `3adfb0df8e24bc18c1aadeeccf3854b289c785a6` introduced the explicit D3D11 transition
profile and shared native library loader, and contained host C++ and Windows x64 JVM no-GPU tests. The ordinary
Windows-native job in the existing publication workflow compiled the D3D11/D3D12 DLLs, but did not execute those
no-GPU JVM and host C++ fixtures. The separate test-style corrections `6d8c18ac8be6b53c940ba10fa8aa05b92143cf79`
and `3c0dd99df25622a02649f6cc234738305ce8bc20` preserve the actual test assertions while making the required names
clear and short.

Add one independent `.github/workflows/verify-windows-d3d.yml` workflow on relevant branch pushes, pull requests
and explicit manual verification. It has read-only contents permission, no packages permission, secrets, remote
publication tasks, or tag trigger. The existing publication workflow is byte-identical (Git blob
`95c6c32898dc9c1e39ad2327308fe3734ca26480`); the EGL/publishing/historical-tag paths are untouched. D3D12 can
extend the separate verification path after its source is integrated, without having to touch this checkout's
publication job.

The Windows 2022 x64 runner uses the existing setup-java v5 Temurin JDK 25 route and the exact existing pinned
MSYS2 UCRT64 action/compiler package. The actual Java specification version and architecture are checked before
the build. Validate checked-out SHA, the known reviewed wrapper JAR and Gradle distribution hashes, the absolute
UCRT64 g++ path and its reported version. The runner explicitly reruns the following tasks on the local desktop
profile, with both compiler properties pointing at that one real executable:

- `:arc-d3d-common:desktopTest`
- `:arc-d3d11:checkNative`
- `:arc-d3d11:compileBridge`
- `:arc-d3d11:desktopTest`

The existing module test JVM alone enables native access. No global process Java flags, hardware sample command,
default Panama opt-in, renderer settings or production FFM code are introduced. A real Windows DLL is exercised
through invalid-window/status/readback error checks without creating a physical GPU device.

## Receipt and safeguards

The gate fails unless both the actual six C++ fixture executables and the built D3D11 library are valid PE32+ x64
images of their expected kind. Check that the exact source fixture inventory is unchanged, and require the four
common loader cases, the existing JNI invalid-window case, and all six D3D11 Panama bridge cases in their actual
JUnit XML suites. Named tests must not be missing, duplicated, failed, errored or skipped; merely compiling DLLs,
having XML files, or marking the Windows-specific assumptions skipped is insufficient. After the real Windows status and boolean-output test succeeds, that test hashes the same absolute
classloader resource resolved by D3dLibraries; the gate requires the sole emitted resource SHA-256 to equal the
generated PE DLL SHA-256. The Gradle invocation itself must have succeeded before reading the evidence. The archived receipt contains the exact source, compiler version,
relative reviewed artifact paths, byte counts, SHA-256 and named actual cases; `hardwareQualified` is explicitly
false. Upload only the sanitized JSON as a CI evidence artifact, not package artifacts or user files.

## Source-level verification

Six synthetic receipt tests passed, including PE x64/DLL type, malformed/truncated images, missing/duplicate/
skipped/failed cases, wrong/unexpected fixture inventory, missing real library and absent/mismatched loaded DLL resource hash. Synthetic fixture files were
never executed. Static checks matched all eleven required actual Kotlin test names and all six C++ source paths,
verified the exact wrapper hash and unchanged publication workflow, and parsed both embedded PowerShell workflow
steps with the installed PowerShell parser. Review of YAML fields confirms no tag or publish route; the local
environment lacks PyYAML for an independent full YAML parser, so the real hosted workflow remains the decisive gate.
Git diff --check passed.

No local Gradle/JVM/native build, GPU launch, package publication, or Git push was performed in this lane.
A future physical D3D11 JNI-vs-Panama sample on an authorized Windows device, FL coverage, captures and measured
performance are separately required; this no-GPU qualification does not replace them.
