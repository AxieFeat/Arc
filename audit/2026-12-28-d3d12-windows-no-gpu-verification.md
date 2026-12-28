# Qualify the D3D12 Panama no-GPU slice independently in Windows CI (2026-12-28 UTC)

- Exact candidate 351d45b26cb8def9797493503cc9629d2fe172c2. The actual separately reported D3D11 hosted run #243
  failed the common D3dLibraryCacheTest style gate (duplicated literals, overlong method names, timeout magic numbers).
  Applied only its reviewed two-file common-test correction 6d8c18ac8be6b53c940ba10fa8aa05b92143cf79 via cherry-pick
  a91f4e79bf58fdecd1a3897fae4e3aa3bf7e703e, not the unrelated D3D11 implementation or workflow.
- Proactively match D3D12 test code to the same reported rules. All current test/function names are at most 30
  characters, named fixture/status/timeout constants replace repeated literals, hidden hardware fixture constants
  are explicit, and the previous unused-callback-parameter suppression is removed. Synthetic callbacks validate
  their required output pointer without writing the deliberately unwritten result. Their normal valid-input assertions
  and production Native/RayFeatureBinding/C++ semantics are unchanged. The actual Windows loaded-library test reports
  the resource SHA-256 only after completing before-open, wrong-thread, failed-open/retry checks. It reads the same
  class-loader resource path as the existing D3dDriver loader; no extra DLL extraction/load.
- Added a distinct branch/PR-only Verify Windows D3D12 Panama hosted workflow using the existing Windows-2022,
  Temurin 21/25 x64 convention (actual JDK versions recorded), checked Gradle wrapper JAR/distribution hashes and
  the existing pinned MSYS2 UCRT64 g++ setup. Detekt runs on JDK21, real common desktopTest, D3D12 checkNative,
  compileBridge, desktopTest and source audit on JDK25 with explicit local desktop profile, build cache disabled and tasks rerun,
  no remote publication. The actual GPU JavaExec task remains manual and is never invoked by hosted CI.
- The independent result verifier requires exactly one non-skipped/non-failed XML row for each of the four common
  and four D3D12 test cases, actual compiled native fixture and generated DLL, the completed Windows loaded-resource
  SHA marker identical to the generated DLL SHA, PE x64 format, new versioned export present, old rayFeatures JNI
  absent, and every remaining JNI export present. Preserve the exact source SHA, XML hashes, toolchain logs, native
  fixture hash and physical DLL hash in a fresh qualification receipt. Upload only CI verification evidence, not
  packages. Distinct from the D3D11 hosted workflow, no existing publication/native-artifact workflow changes.
- Lightweight actual local verification only: all changed D3D12 Kotlin/test function names <=30, no repeated literal
  with count >=3, no new suppression, lines <=150; both PowerShell verifier scripts and five embedded workflow
  PowerShell blocks parse; exact wrapper/toolchain and no-GPU/non-publication source gates match. One synthetic
  positive and ten synthetic rejection controls passed (missing/skipped/duplicated FFM tests, missing loaded marker,
  different DLL bytes, old JNI, missing new/remaining export, missing native fixture, wrong PE architecture).
  Synthetic controls write no qualification receipt. No local JVM/Gradle/native/GPU execution or push. Actual
  hosted workflow must still compile, execute and qualify this exact candidate before any dev merge.
