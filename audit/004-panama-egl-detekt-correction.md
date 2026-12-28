# Correct the first hosted EGL Detekt gate

Exact failing source: `2f7c8a62b3eff8b77cb6a9f982a17ec4ce4afe5f`.
Hosted workflow run #244, job 161558320085, reached
`:arc-egl:detekt` and failed with nine weighted findings. The
subsequent Windows/macOS native jobs did not run. No native test or
publication success is implied by that invocation.

The actual Detekt feedback identified seven test function names above
the project's 30-character maximum and two mixed-brace `when`
expressions in the EGL resolver and FFM binding. This is a narrow
style-only correction:

| Previous test | Reviewed replacement |
|---|---|
| `preservesNonMacHandlesWithoutLoadingTheLibrary` | `preservesNonMacHandles` |
| `requiresNonNullMacInputAndResult` | `rejectsNullMacInputAndResult` |
| `selectsOnlySupportedHostsAndMacArchitectures` | `selectsSupportedHostsAndArch` |
| `convertsUnsignedWordsWithoutTruncation` | `validatesUnsignedWords` |
| `roundTripsNativeWidthAndRejectsUseAfterClose` | `roundTripsAndRejectsClosed` |
| `rejectsMissingLibraryAndAbsentAbiSymbol` | `rejectsInvalidLibraries` |
| `loadsActualPackagedMacLibraryAndRejectsInvalidCallsBeforeDereference` | `guardsPackagedMacCalls` |

Both mixed-block expressions now use explicit braces in every branch.
All tests retain the same bodies, assertions, conditions, inputs and
native access gates. There is no Detekt suppression or baseline change,
no skipped test, no production ABI or control-flow change.

A source-only diff and whitespace check were performed. Actual hosted
Detekt and subsequent native/packaging verification require a new CI
run of this exact corrected source. No local Gradle/JDK/native build,
push or publication was invoked in this correction.
