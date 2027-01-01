# Separate ray feature binding and malformed-mask tests

Base: public Arc fix/d3d12-panama-ray-mask provider commit 7da8f9d0aedb78105ef7897b76dcf633f7cd349b, exact tree b022d1672421f7895228af0e03b4a1637e9985cc (locally mapped from 26f7a703491a6144181c67d94148e44580266b54).

The actual Windows job 164433047666 (run 53100764339, step 6) and Linux job 164433048223 (run 53100764429, step 6) both stopped on Detekt TooManyFunctions: RayFeatureBindingTest had 11 functions at the reported class threshold 11, and its Companion had 14 at object threshold 11. Independent readback of both job logs confirmed the same two findings. The Windows DLL compilation/no-GPU and loaded-library acceptance steps were skipped. These previous runs did not qualify the new D3D12 behavior.

Split tests by responsibility rather than altering the rule or suppressing the findings. RayFeatureBindingTest now owns binding/export identity, valid capability values, diagnostics and status priority (four test methods; five direct class functions, eight companion functions). RayFeatureMaskTest owns the two partial-word and two unknown-bit regressions (four test methods; six direct class functions, five companion functions). RayFeatureBindingFixture owns the small shared confined upcall/lookup and successful full-word callback (three methods). The same public test classes and exact JVM static callback signatures use the existing FFM descriptor; the helper only takes the owning test class instead of hard-coding the old class. Production RayFeatureBinding, v1 output mask, native ABI, JNI selection, build scripts, test assertions, CI workflow and Detekt configuration are untouched.

Source-level validation compared the exact bodies of all eight original JUnit methods, the original callbacks and their output/diagnostic writes, existing descriptor, scope and lookup, and the unchanged production source. All eight methods are retained byte-for-byte; the original three required Windows receipt identities stay in RayFeatureBindingTest. The full existing desktopTest task includes both new class groups. No receipt acceptance checks are loosened, and no new test is presented as already passing. The new files satisfy a static LF/whitespace and line-length check.

The previous focused recipe named only the former single test class. After the split, both exact classes must be included if running a focused test instead of the full suite:

```bash
./gradlew -Parc.localDesktop=true :arc-d3d12:desktopTest --tests arc.d3d12.RayFeatureBindingTest --tests arc.d3d12.RayFeatureMaskTest --rerun
```

**Not run here:** Gradle, JUnit, native C++, Detekt and CI reruns were not executed. The next normal CI run must verify the corrected style, compilation and actual platform tests. No native Windows DLL, GPU or migration qualification is claimed by this organization-only commit.
