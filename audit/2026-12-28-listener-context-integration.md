# Integrate the optional listener context API

## Proven provenance and scope

The qualified framebuffer and local Maven layout checkpoint is
`dc2f33e403b7774ec52372ab90e26dccca10473c`. The preserved audio work came from
`a48d7e25ccd592fb863aa7c57916efe8587f8647` (implementation) and
`458fa437cf11dba600c5f56a67eb70863be99ad5` (documentation), whose base
`77d67c4dd452c029db3ce34865b2f2b3b6853496` is an ancestor of the qualified checkpoint.
The audio subtree was otherwise unchanged between that common base and the qualified layout.
An ordinary two-parent merge, `5ca1c40dd1eb59167042758f6669e10f07f34847`, preserved both original
commits. This integration is a separate feature branch, not a change to the user's checkout or to dev.

The original Sound and SoundEngine source blobs remain byte-for-byte unchanged (Git object IDs
`a7d150f86a13beebb570911ba4b9688ac792c807` and `b7070299724679fcf639acd38e6f48981f6d2bd8`).
The four additive public common contracts expose only Arc abstractions and the existing public vector type;
native OpenAL constants and handles remain in the existing internal desktop implementation and its backend tests.
No Aurora, Pixzel, renderer, framework, dependency version, local Maven default closure, or remote publication
configuration is changed. The earlier verified framebuffer API is not evidence that these audio changes compile.

## Ownership and regression scope

An engine exposes a single optional listener, not per-recipient listener contexts. The actual engine monitor
serializes listener updates, voice controls and context start/stop. A caller must own the listener updates.
The position and orientation native operations are not an atomic mixer transaction; a driver failure may leave
a partial listener update. The API does not claim per-recipient authorization or hardware rendering qualification.

Tests now verify an invalid pose leaves the previously submitted coordinates intact, a restarted context restores
both default position and orientation, and a stopped engine's stale voice cannot be replayed or have its space
changed after a new context starts. Closing the stale handle must not affect its successor. Existing tests verify
world/relative sibling isolation, paused changes, and relative mode surviving source replacement. The backend
test inspects its own private source handle, without adding any public native-access method.

New public KDoc uses the established multiline form. The existing audio module build scripts apply
multiplatform, publishing and KSP but not Detekt; the guide no longer promises nonexistent module Detekt tasks.
Repository-wide Detekt and strict syntax/file naming checks remain required.

## CI and independent qualification

The existing nonpublishing source plan now has an explicit `audio-tests` member, selecting
`:arc-extensions:arc-audio:arc-audio-openal:desktopTest` under the JDK 25 phase. That module already selects
the real OpenAL Soft null driver in its Test configuration; no audio device or audible output is required.
The normal hosted plan still resolves its own source revision and retains graphics/native/style gates.
Publication continues to require a separately authorized manual workflow dispatch.

Local source checks confirmed the exact merge ancestry, byte-identical old interfaces, no native imports in the
four new common files, scoped paths and clean diff. The shell harness's normal local Windows invocation hit the
unavailable WSL bash shim before launching its fake Gradle. An in-memory diagnostic with explicit Git Bash and
Windows path handling verified the new audio-plan success and non-retrying assertion failure; the complete
existing Ubuntu-oriented suite remains to be run under its native hosted environment (some old retry-delay
controls do not observe the fake sleep command on Windows). This is only synthetic dispatch coverage, not
compilation or native audio evidence.

For independent QA use JDK 25 from the feature checkout and the local desktop profile:

- `gradlew.bat -Parc.localDesktop=true :arc-extensions:arc-audio:arc-audio-core:compileKotlinDesktop :arc-extensions:arc-audio:arc-audio-openal:compileTestKotlinDesktop`
- `gradlew.bat -Parc.localDesktop=true :arc-extensions:arc-audio:arc-audio-openal:desktopTest --tests arc.audio.ListenerPoseTest`
- `gradlew.bat -Parc.localDesktop=true :arc-extensions:arc-audio:arc-audio-openal:desktopTest`
- `gradlew.bat -Parc.localDesktop=true auditStyle -Parc.style.strict=true`; run repository Detekt on the existing JDK 21 host.

Validate legacy compiled consumer/backend linkage, optional capability rejection, and no new raw public signatures.
If artifact qualification is needed, publish the audio root and desktop variants in an isolated Maven local together
with their exact Arc core/annotations closure using the existing conventions. Do not mix the unqualified audio
snapshot into the already qualified 12-artifact local layout or activate Aurora. A separate owner and recipient
integration test must precede any Aurora audio adoption. No Gradle/JVM/native audio, artifact publication, network
push, remote branch merge, or external upload was executed by this source-only lane.
