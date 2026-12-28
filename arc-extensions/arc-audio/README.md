# Audio playback

A loaded `Sound` is one independently controlled playback. Calling `play()` on that
object restarts it if playing, or resumes it if paused. To play the same effect at
two positions at once, use two voices instead:

```kotlin
val hit = SoundLoader.WAV.load(wavBytes)
val echo = hit.createVoice()
hit.play(position = Vector3F(-1f, 0f, 0f))
echo.play(volume = 0.4f, position = Vector3F(1f, 0f, 0f))
```

Keep these handles while playback is needed. Close each one when finished; closing
`hit` does not stop `echo`. A voice created from any open voice shares the same
decoded samples but starts idle with default controls and no completion callback.
Use mono samples for positional effects. Other backends may not support this API:
check `supportsIndependentVoices` before calling `createVoice()` in portable code.

OpenAL uploads WAV, Ogg Vorbis or caller-supplied PCM16 just once per loaded sound.
The last closed voice releases that upload. Loading a cue or creating an idle voice
does not consume a mixer source. Active and paused voices each hold one source.
Stopping, closing, or observing natural completion frees that slot before the
completion callback runs. If a pause races the real end of playback, a finished
sound is not turned into a paused voice; its callback still runs on the engine's
monitor thread unless stopped, closed or replaced before dispatch. If all slots are in use, starting another voice fails
with `IllegalStateException`; no playing voice is stolen and the idle voice can
be retried. Stopping the engine invalidates all its voices, even after a restart.

Optional listener pose and per-voice coordinate frames are described in the
[listener guide](listener.ru.md). They preserve the original Sound and SoundEngine
interfaces; check the optional spatial capabilities before selecting listener-relative audio.

The OpenAL desktop tests use the OpenAL Soft null driver, so they exercise an actual
mixer without requiring audio hardware or producing audible output:

```sh
./gradlew :arc-extensions:arc-audio:arc-audio-openal:desktopTest
```

To check warmed CPU heap allocation for monitoring active sounds on HotSpot, set
`JAVA_TOOL_OPTIONS=-Darc.tests.audioAllocations=true` before running the same task.
The probe reads actual OpenAL source state 65,536 times per batch and verifies
that polling does not allocate a NIO wrapper for each voice. It does not measure
playback latency or device memory.
