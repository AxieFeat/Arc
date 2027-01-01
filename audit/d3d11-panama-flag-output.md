# D3D11 Panama boolean output validation

## Decision and impact

Base: [AxieFeat/Arc dev at cbf37e09](https://github.com/AxieFeat/Arc/commit/cbf37e09442a5db2150897af2386fe8f975fd0da).
The production change is confined to the existing desktop D3D11 Panama bridge.
It hardens two existing FFM calls. No additional operation has moved from JNI.

The v1 ABI separates the return status from a caller-owned signed 32-bit boolean.
`Arena.allocate(JAVA_INT)` supplies zeroed storage. Before this change, status zero
without a store passed the same check as an explicit false. A one-byte zero store
also passed. This is a demonstrated decoder defect under a malformed response.
The checked-in C++ implementations write a full word on success. There is no evidence
that the current Windows DLL omits that store in ordinary operation.

* `D3dContext` reads `bridge.downlevel()` when constructing capabilities. A false result
  enables compute, storage buffers and indirect drawing and raises texture and vertex limits.
  Accepting a missing answer could therefore advertise features the device lacks.
* `D3dBuffer.isReady` queries `bridge.ready(id)` for pending readback only. A missing
  answer could masquerade as continued GPU work. An explicit false must remain valid.

The existing inline decoder now writes -1 before each operation. Each byte is then
0xff, so an untouched byte prevents the word from decoding as 0 or 1 on either endian
layout. This detects omitted and short writes. It cannot detect an incorrect but
well-formed value or protect against an out-of-bounds native store. Status validation
still precedes output decoding. Status 1 requests the same thread's diagnostic and
unexpected statuses still fail immediately. A malformed successful response raises
IllegalStateException. No operation is retried through JNI.

The helper changed from private to Kotlin internal inside the internal bridge for
direct desktop friend-test access. The JVM emits a module-mangled method and a
synthetic accessor for the private status check. Public Arc interfaces, driver
selection, common source sets, native exports and build scripts are unchanged.
Both production call sites remain inline. The attached javap listings show the
store before DeviceCalls.downlevel and BufferCalls.ready, followed by status and
word validation. The change adds one integer store per query, with no new arena,
lookup, allocation or retained pointer. No performance claim is made.

## Source and ABI review

| Path | Ownership and dispatch |
| --- | --- |
| D3D common | D3dApplication validates the platform owner, loads the driver and opens the device before creating D3dContext. Context setup failure closes the bridge and preserves cleanup failures as suppressed exceptions. Release invalidates the context before close. D3dLibraryCache serializes loading per backend and class loader, rejects recursion and clears failed attempts. D3dLibraries extracts the Windows x64 DLL and calls System.load. |
| D3D11 JNI | Direct3D11 selects Native unless arc.d3d11.panama is true at initialization. The JNI downlevel and ready functions return jboolean from the current device under the existing JNI exception handling. Their implementations are in d3d11.cpp and the shared bridge.hpp. |
| D3D11 opt-in | PanamaBindings uses loaderLookup after loading, checks ABI version 1 and caches handles. PanamaBridge requires the driver class loader and rejects virtual render threads. capture, program, texture, draw and kernel still call JNI. The C functions share the translation unit's thread-local device with JNI. An absent symbol or rejected ABI fails binding. No second loader or fallback device is introduced. |
| D3D12 | Native uses JNI for device management and already uses RayFeatureBinding for ray features. The ready and upload properties select independent, composable overrides. ReadyBinding initializes the boolean to -1. RayFeatureBinding distinguishes zero from an unwritten mask. UploadBridge borrows the direct slice capacity synchronously, fences the source lifetime and leaves GPU storage native-owned. These bindings resolve named exports through loaderLookup and use confined call storage. |
| EGL | NativeEGLBridge passes Linux and Windows handles through. The macOS path lazily opens a specific library with libraryLookup in a shared arena. The binding resolves arc_egl_get_native_layer_v1 at pointer width, closes on binding failure and retains the production library for process lifetime. The layer belongs to the view. Host tests use a scoped stub and an incompatible library. |

For D3D11, compare `backend/render/arc-d3d11/src/main/cpp/panamaBridge.hpp` and
`desktopMain/kotlin/arc/d3d11/PanamaBindings.kt` within that module:

| Export | Windows x64 source signature | Java 25 layout |
| --- | --- | --- |
| arc_d3d11_downlevel | int32_t (int32_t*) | JAVA_INT (ADDRESS) |
| arc_d3d11_ready | int32_t (int32_t, int32_t*) | JAVA_INT (JAVA_INT, ADDRESS) |

Both functions check for a destination and assign the result of the corresponding
GPU query as 0 or 1. ErrorState in panamaCall.hpp translates C++ failures to status
and bounded thread-local text. The output segment belongs to one confined call and
is closed on return or exception. Native code must never retain its address.
The DLL lifetime is independent of the temporary segment. D3D11 upload borrows the
direct buffer through the synchronous call and fences its reachability. Readback
copies mapped bytes before unmap and copies scratch to Java only after success.
These paths were reviewed and left unchanged.

## Linux x86-64 evidence

The separate evidence ZIP contains the raw logs, XML, compiler versions, disassembly
and a small C fault probe. The probe exports only test functions, uses no Arc symbol
names and implements no driver. FlagProbe.java invokes the compiled decoder by
reflection so the unmodified private base method can be measured. Java 25 downcalls
into the host C library exercise both pointer signatures with native access enabled
and illegal native access denied. Tests in the repository use the existing desktop
test configuration and JDK upcall stubs, with no test DLL on the driver search path.

| Input with success status | Exact dev | Fixed |
| --- | --- | --- |
| Missing output, pointer only | false | IllegalStateException |
| Missing output, ID and pointer | false | IllegalStateException |
| One zero byte | false | IllegalStateException |
| Full int32_t 0 or 1 | false or true | false or true |
| Full int32_t 2 | IllegalStateException | IllegalStateException |

The negative JUnit run used the new test file and only the helper visibility change
against dev. Two of three tests failed because the call returned false. The first
assertion stopped that test before the indexed call. The independent C probe
exercised both shapes on dev. All three tests passed after the fix, including the
status-before-result check, scope closure, rejection of malformed words and recovery
with a subsequent valid result.

## Verification recipe and limits

Use the repository wrapper, a writable Gradle user home and a writable Android
plugin user directory. The local desktop profile avoids unrelated target setup.
On Linux the native tasks compile host fixtures with GCC 14.2.0. This run used
Temurin 25.0.5.1 for FFM and Temurin 21.0.13.1 for Detekt.

```bash
./gradlew -Parc.localDesktop=true checkNative \
    :arc-d3d-common:desktopTest --rerun :arc-d3d11:desktopTest --rerun \
    :arc-d3d12:desktopTest --rerun :arc-egl:desktopTest --rerun --continue
./gradlew -Parc.localDesktop=true auditStyle -Parc.style.strict=true :arc-d3d11:desktopTest --rerun
JAVA_HOME_25_X64="$JAVA_HOME" JAVA_HOME="$JDK21" ./gradlew -Parc.localDesktop=true :arc-d3d11:detekt
```

The root checkNative task ran 25 portable C++20 fixtures (6 common, 6 D3D11,
13 D3D12), including the D3D11 status and dispatch checks. The EGL verification
built compatible and missing-symbol host libraries, exercised the binding and ran
a separate native-access-denied JVM. These checks cover Linux host behavior only.

The forced JVM rerun covered the following suites. Counts exclude earlier executions.

| Suite | Passed | Skipped | Failures or errors |
| --- | ---: | ---: | ---: |
| arc-d3d-common | 23 | 0 | 0 |
| arc-d3d11 | 10 | 3 | 0 |
| arc-d3d12 | 15 | 2 | 0 |
| arc-egl | 6 | 1 | 0 |
| Total | 54 | 6 | 0 |

Five tests require Windows x64 and one requires macOS. Their names appear in
`rerun-tests.txt`. The initial Detekt pass flagged three overlong test method names.
The only subsequent test edit shortened those names. See `test-names.patch` in the
evidence. The production implementation stayed unchanged after the first passing run.
Final D3D11 Detekt passed on JDK 21. Strict auditStyle reported zero findings across 1,226 Kotlin files.

No Windows DLL, Windows calling convention, real HRESULT, device lifecycle, macOS
Cocoa layer or GPU was exercised here. The C probe uses the host ABI and the JUnit
upcalls exercise JDK linkage. Neither establishes that the Windows binary exports
the expected symbols. The next qualification step is to run the existing three
Windows x64 D3D11 no-GPU tests against the packaged DLL, then compare JNI and opt-in
FFM on a real device at standard and downlevel feature limits, including pending
readback and context recreation. Keep JNI as default through that review.
