# Listener support audit

Base `77d67c4dd452c029db3ce34865b2f2b3b6853496` was read from the local Arc repository's origin/dev. The prior public-boundary audit (thread 01a2bb22-de68-7290-940f-6403776a35b9) identified the gap in Sound.kt lines 39–73, SoundEngine.kt lines 15–104 and AlSound.kt lines 76–83 and 139–175. At that revision a voice could set AL_POSITION. Neither listener control nor source-relative selection was available.

## Public boundary

The original Sound and SoundEngine files remain byte-for-byte unchanged. Their default arguments, callbacks, provider and PCM paths stay intact. The optional subinterfaces SpatialSoundEngine and SpatialSound are the capability checks. A caller requiring both must reject either missing type before changing state. Legacy implementations acquire no methods or implied capabilities. Binary compatibility still needs a compiled consumer check.

ListenerPose rejects non-finite world positions, invalid unit lengths and non-orthogonal axes before backend access, including through data-class copy. SpatialSound.space selects a coordinate frame only. Use mono content for directional playback. Stereo spatialization, per-recipient contexts, attenuation policy and ownership revocation are outside this API.

## Backend review

AlSoundEngine.setListener checks the running state under the engine monitor. It submits position and then forward/up in OpenAL order using a shared six-float array. The calls are serialized with controls and shutdown but are not an atomic mixer transaction. On a driver error, stop submitting dependent audio until the owner reapplies a complete valid pose or recreates the context.

AlSound.space applies AL_SOURCE_RELATIVE to an existing source before storing the new frame. Idle voices only store the selection. acquireSource restores relative mode before playback and retains OpenAL's world default otherwise. A new sibling retains samples only. Stopping or finishing releases the handle without resetting the frame. The desktop test uses reflection solely to read the private handle for driver assertions.

## Verification still required

Static review checked the source paths and local LWJGL 3.4.3 AL10 declarations. The direct compiler preparation script was interrupted before any compiler result or class output. No passing compile, test or native result is claimed.

Once the machine slot and permissions are available, run separately from the repository root on Windows.

1. Compile with `gradlew.bat :arc-extensions:arc-audio:arc-audio-core:compileKotlinDesktop :arc-extensions:arc-audio:arc-audio-openal:compileTestKotlinDesktop`.
2. Run `gradlew.bat :arc-extensions:arc-audio:arc-audio-openal:desktopTest --tests arc.audio.ListenerPoseTest` for CPU validation. Run `gradlew.bat auditStyle -Parc.style.strict=true` and the repository's existing Detekt gate on JDK 21. These two audio modules do not currently apply the Detekt plugin, so there is no separate audio Detekt task.
3. With native execution authorized, run `gradlew.bat :arc-extensions:arc-audio:arc-audio-openal:desktopTest` using the configured null driver. Check listener readback, lifecycle, sibling isolation, paused changes and replay. Compile a legacy caller and backend against the base, run unchanged against updated artifacts and verify missing capabilities are rejected.
4. In a separately authorized integration test, move and rotate around a fixed mono source. Confirm the local cue follows the listener, other voices remain independent and revoking one recipient closes only its owned voices. Aurora must admit the modules and consume the updated Arc revision first. No Aurora dependency or adapter was changed here.
