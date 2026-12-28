# Verify actual KMP desktop test identities

The independent D3D11 hosted Gradle run reached its receipt verifier after passing 48 tasks, revealing a
Kotlin Multiplatform JUnit XML format mismatch. The current Arc desktop XML uses
`name="BufferReadIntoTest[desktop]"` for the suite, fully qualified `classname="arc.graphics.BufferReadIntoTest"`,
and `name="validatesBeforeReading()[desktop]"` for the testcase. The D3D12 receipt reader only removed
a bare method parentheses suffix, so it would reject the same real format.

Normalize only the exact ASCII method name with the literal `()[desktop]` suffix after requiring the
exact short-class `[desktop]` suite. Retain the fully qualified class, unique test identity, skip/failure/error,
eight required tests, native export and loaded library digest checks. No platform fallback or ignored
test is accepted. Add synthetic wrong-target and wrong-suite rejections; use actual KMP XML structure
in all synthetic controls. The existing always-upload workflow already publishes the two test XML sets
and diagnostics on failure; no workflow change is needed.

PowerShell synthetic receipt checks: 1 positive and 12 negative controls passed. These synthetic bytes
establish only parser behavior, not native or JVM qualification. No local JVM, Gradle, native build,
hardware witness, or push was invoked.
