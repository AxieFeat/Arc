# Align Panama bridge qualification tests with existing style limits

The observed common-module Detekt failure was corrected separately in 6d8c18ac. A conservative source inspection
of the next module identified six new PanamaBridgeTest function names longer than the same configured 30-character
limit, and inline ABI fixture numbers outside the shared allowed literal list. Apply the same existing naming and
constant convention before the next hosted run rather than suppressing rules.

The six original cases remain: explicit transition profile; exact direct slice capacity/content/cursor; invalid
read destination before native access; rejection of virtual threads; real Windows invalid HWND/invalid buffer
readback; separation of C status, diagnostics and the untouched boolean sentinel output. Their numeric inputs,
expected data, return values, error assertions and Windows assumption are unchanged. Expected slice contents are
constructed from the exact declared start/count; readback compares the prior sentinel byte copy after failure.
No production FFM code, native export, test registration, detection settings or existing JNI test changes.

Read-only checks confirmed all new Kotlin function names within the configured maximum and no new overlength
non-comment lines; git diff --check passed. This is a source style correction, not a confirmed hosted Detekt rerun,
compiled test, native DLL qualification or GPU result.
