# Reject incomplete and out-of-domain D3D12 v1 ray-feature results

Base: Arc dev `cbf37e09442a5db2150897af2386fe8f975fd0da`, tree `c62e4d0c2451e9a33400c138ef5dc2f4961d69b0`. This is a separate source-only correction to the existing D3D12 Panama capability query, not a D3D11 migration, a new backend, an ABI revision, or a logging change.

## Contract and defect

The existing `arc_d3d12_ray_features_v1` export in `backend/render/arc-d3d12/src/main/cpp/dxr.hpp` calls the actual native owner's `gpu().features`. The current `rays.hpp` initializes that mask to zero and only adds bits 1 (query) and 2 (pipeline). The export in `rayFeatureBridge.hpp` returns the status independently of a caller-owned signed 32-bit mask, writes a full word on success and keeps the diagnostic buffer distinct. No valid v1 feature mask contains any other bit. The D3dContext consumes the low two bits separately to expose public capabilities; it is unsafe to accept a malformed successful result just because it differs from one sentinel.

The existing Java decoder initializes the mask to `Int.MIN_VALUE` and only rejects that exact returned value. A malformed native function could write just the least-significant byte to one and return success: the remaining sentinel bytes encode 0x80000001, which would advertise query. A store of zero to just the most-significant byte instead yields a seemingly valid zero. A full but unknown positive bit or negative mask likewise passes the old decoder. This defect is in the receiving contract under malformed responses. The inspected current native source writes a complete valid result; no faulty Windows DLL behavior has been observed.

## Narrow change

Initialize the entire confined result word to -1, then, after the existing status/diagnostic check, reject the unwritten sentinel and any result containing a bit outside the defined v1 mask. Each byte of -1 is FF; any byte remaining from this sentinel after a partial store is outside every valid 0..3 result. This holds in both endian layouts. All four v1 flag combinations retain their values, including zero and either individual bit. The existing diagnostic for an entirely unwritten result is preserved, and other malformed masks receive an explicit invalid-mask diagnostic. The decoder cannot detect a native store of an incorrect but otherwise valid complete word, nor prevent out-of-bounds native writes.

No extra allocation, native call, retained pointer, JNI fallback, global state, class-loader ownership, thread ownership, driver selector, public API, native export, or build configuration is introduced. The existing scoped arena closes on both valid and exceptional exits. D3D12 JNI/native operations and the existing ray feature call continue to follow their existing selection/lifetime policy.

## Regression plan and evidence boundary

Extend the existing desktop JVM test with real Java FFM downcalls to bounded JDK upcall stubs. The tests cover all valid masks 0,1,2,3, successful no-store, failed status with a valid-looking complete mask, isolated low-byte and high-byte writers, and full positive/negative unknown masks. The two byte-only callbacks select the actual native byte order rather than assuming an endian layout; they each fail against the old decoder for an independent reason. Existing missing-symbol, invalid export, and native diagnostic tests remain.

Eight distinct JUnit test methods are authored. To obtain a meaningful red result, copy only the extended test file into a fresh exact base checkout (do not copy the production correction), run the actual test task, and retain XML and raw logs; four new malformed-mask test methods are expected to fail. Then run the identical test file against the fixed production source and retain its actual results:

```bash
./gradlew -Parc.localDesktop=true :arc-d3d12:desktopTest --tests arc.d3d12.RayFeatureBindingTest --rerun
./gradlew -Parc.localDesktop=true checkNative :arc-d3d12:desktopTest --rerun
./gradlew -Parc.localDesktop=true auditStyle -Parc.style.strict=true
JAVA_HOME_25_X64="$JAVA_HOME" JAVA_HOME="$JDK21" ./gradlew -Parc.localDesktop=true :arc-d3d12:detekt
```

Source review checked the exact C++ mask owner, descriptor, status-before-read path, confined ownership and diff scope. A small arithmetic model checked all 15 proper byte-write subsets for each valid value on both endian layouts (120 cases) against the full-FF sentinel: none admitted a partial word. Both changed Kotlin files passed a static line/whitespace check and `git diff --check`. The mathematical model is not a JVM, driver or hardware test.

**Not run:** Gradle, JUnit, native C++, Detekt and full repository style tasks have not been executed for this commit. No Windows DLL, actual GPU, macOS backend or ray hardware qualification is claimed. Native Codex qualification should independently measure this exact source and tests before release or merging into dev.
