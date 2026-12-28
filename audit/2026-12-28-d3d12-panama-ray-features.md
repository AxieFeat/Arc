# Move the D3D12 ray capability query to a versioned Panama call (2026-12-28 UTC)

- Exact source base dc2f33e403b7774ec52372ab90e26dccca10473c, verified dev. Scope is deliberately one real vertical
  slice: DxrBridge.rayFeatures() retains the same Kotlin Int contract (including zero), while the internal D3D12 implementation
  calls one cached FFM downcall. Every other JNI declaration/export, JNI open/close lifecycle, resource ownership and public
  graphics capability calculation is unchanged. No FFM/native symbols leak into the consumer's public API or common source sets.
- The existing D3D12 DLL/translation unit now exports extern C arc_d3d12_ray_features_v1(int32_t* output, char* error,
  int32_t capacity) noexcept. Invoke the existing gpu().features on its actual thread_local current; no duplicate device,
  handle registry, generation, error TLS or fake feature value. Success status is independent of valid flag zero. Validate
  output alignment/null, error capacity/null and non-overlap; reject invalid arguments before calling gpu(). Copy bounded
  error text into caller-owned storage with NUL termination when a valid positive capacity buffer is provided; overlapping
  buffers cannot safely provide both an unchanged output and diagnostic and are rejected untouched. Do not retain pointers.
  Catch std::exception and all other exceptions within the noexcept boundary. Remove the obsolete rayFeatures JNI export,
  not the remaining JNI methods; no silent fallback to it.
- D3D12 Native lazily resolves the unique export with SymbolLookup.loaderLookup() in the same class loader that owns the
  existing D3dDriver System.load. Require that class-loader identity explicitly; do not extract/load another DLL or use
  a second libraryLookup. The common single-DLL cache exact 708e5f1beb90c294568e76065ebedb6c36566d81 is an independent
  reviewed dependency to merge by ordinary ancestry before qualification. The confined output/error arenas live only for
  the synchronous query; the native library lives with the existing class loader. Missing/null/heap symbol address fails
  before native binding, no partial cached result; malformed or unwritten output cannot manufacture feature zero.
- Authored portable C++ fixture for valid flags, error status/text, null/invalid length/alignment/overlap, truncation,
  unknown exception and simulated thread-local open/foreign/close/reopen. Authored real FFM JVM upcall/downcall control
  with the exact descriptor for zero/flags, missing/invalid binding, native diagnostic, unterminated error, unwritten result.
  Default desktop test checks the actual packaged D3D12 DLL when on Windows x64, no active owner, another platform thread,
  same cached DLL across driver instances, failed open and retry with no owner. No active-GPU claim from these tests.
- Authored explicit JavaExec verifyPanamaHardware (not part of default test/check) using a test-only GLFW dependency and
  hidden Win32 NO_API window on the Java main thread. Actual JNI device open -> FFM query -> foreign thread refusal while
  owner remains active -> close -> reopen/query/close. Always close device then destroy window and terminate GLFW. Native
  access enabled inside test/witness child JVMs, not Gradle daemon. This hardware witness requires separate explicit opt-in
  and an actual Windows x64 GPU/driver; not executed here. Consumer applications must enable native access themselves.
- Read-only source checks passed: exact all other JNI methods unchanged, export descriptor/256-byte error capacity
  agree, no duplicate library load, six Kotlin/build inputs UTF-8/LF, max line length 150 and clean whitespace.
  Inspected exact local JDK25 FFM source signatures. No JVM compilation, Gradle tasks, native C++ build, DLL export check,
  GPU run, CI, publication or push performed here. Full module/ABI/native and real hardware qualification remains required.
