package arc.audio

import korlibs.math.geom.Vector3F
import org.lwjgl.openal.AL10.AL_BUFFER
import org.lwjgl.openal.AL10.AL_FALSE
import org.lwjgl.openal.AL10.AL_GAIN
import org.lwjgl.openal.AL10.AL_LOOPING
import org.lwjgl.openal.AL10.AL_NO_ERROR
import org.lwjgl.openal.AL10.AL_PITCH
import org.lwjgl.openal.AL10.AL_POSITION
import org.lwjgl.openal.AL10.AL_SOURCE_RELATIVE
import org.lwjgl.openal.AL10.AL_SOURCE_STATE
import org.lwjgl.openal.AL10.AL_STOPPED
import org.lwjgl.openal.AL10.AL_TRUE
import org.lwjgl.openal.AL10.alBufferData
import org.lwjgl.openal.AL10.alDeleteSources
import org.lwjgl.openal.AL10.alGenSources
import org.lwjgl.openal.AL10.alGetError
import org.lwjgl.openal.AL10.alSource3f
import org.lwjgl.openal.AL10.alSourcePause
import org.lwjgl.openal.AL10.alSourcePlay
import org.lwjgl.openal.AL10.alSourcef
import org.lwjgl.openal.AL10.alSourcei
import org.lwjgl.openal.AL10.nalGetSourcei
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.memGetInt
import java.nio.ShortBuffer

internal class AlSound private constructor(acquireSamples: () -> AlSoundBuffer) : SpatialSound {

    private var samples: AlSoundBuffer? = null
    private var source = 0
    private var onEnd: (Sound.() -> Unit)? = null
    private var playback = 0L

    override val supportsIndependentVoices: Boolean get() = true

    @Volatile
    override var isPaused = false
        private set

    @Volatile
    override var isPlaying = false
        private set

    @Volatile
    override var volume = 1f
        set(value) {
            require(value.isFinite() && value >= 0f)
            synchronized(AlSoundEngine) {
                checkOpen()
                if (field == value) return
                if (source != 0) {
                    alSourcef(source, AL_GAIN, value)
                    checkError()
                }
                field = value
            }
        }

    @Volatile
    override var pitch = 1f
        set(value) {
            require(value.isFinite() && value > 0f)
            synchronized(AlSoundEngine) {
                checkOpen()
                if (field == value) return
                if (source != 0) {
                    alSourcef(source, AL_PITCH, value)
                    checkError()
                }
                field = value
            }
        }

    @Volatile
    override var space = SoundSpace.WORLD
        set(value) {
            synchronized(AlSoundEngine) {
                checkOpen()
                if (field == value) return
                if (source != 0) {
                    alSourcei(source, AL_SOURCE_RELATIVE, if (value == SoundSpace.LISTENER_RELATIVE) AL_TRUE else AL_FALSE)
                    checkError()
                }
                field = value
            }
        }

    @Volatile
    override var position = Vector3F.ZERO
        set(value) {
            requireFinite(value)
            synchronized(AlSoundEngine) {
                checkOpen()
                if (field == value) return
                if (source != 0) {
                    alSource3f(source, AL_POSITION, value.x, value.y, value.z)
                    checkError()
                }
                field = value
            }
        }

    @Volatile
    override var isLoop = false
        set(value) {
            synchronized(AlSoundEngine) {
                checkOpen()
                if (field == value) return
                if (source != 0) {
                    alSourcei(source, AL_LOOPING, if (value) AL_TRUE else AL_FALSE)
                    checkError()
                }
                field = value
            }
        }

    init {
        synchronized(AlSoundEngine) {
            check(AlSoundEngine.isLoaded) { "Start the sound engine before loading a sound" }

            try {
                samples = acquireSamples()
                AlSoundEngine.register(this)
            } catch (failure: Throwable) {
                release()
                throw failure
            }
        }
    }

    constructor(pcm: ShortBuffer, format: Int, sampleRate: Int) : this({
        AlSoundBuffer { buffer -> alBufferData(buffer, format, pcm, sampleRate) }
    })

    constructor(pcm: ShortArray, format: Int, sampleRate: Int) : this({
        AlSoundBuffer { buffer -> alBufferData(buffer, format, pcm, sampleRate) }
    })

    override fun createVoice(): Sound = AlSound { checkOpen().retain() }

    private fun checkError() {
        val error = alGetError()
        check(error == AL_NO_ERROR) { "OpenAL error $error" }
    }

    private fun checkOpen(): AlSoundBuffer = checkNotNull(samples) { "Sound is closed" }

    private fun requireFinite(position: Vector3F) {
        require(position.x.isFinite() && position.y.isFinite() && position.z.isFinite()) { "Sound position must be finite" }
    }

    override fun play(volume: Float, pitch: Float, position: Vector3F, loop: Boolean, end: Sound.() -> Unit) {
        synchronized(AlSoundEngine) {
            checkOpen()
            require(volume.isFinite() && volume >= 0f && pitch.isFinite() && pitch > 0f) { "Invalid sound volume or pitch" }
            requireFinite(position)

            // Reserve a source before changing any controls; a saturated mixer must leave this sound retryable.
            val acquired = source == 0
            if (acquired) acquireSource()
            try {
                if (this.volume != volume) this.volume = volume
                if (this.pitch != pitch) this.pitch = pitch
                if (this.position != position) this.position = position
                if (isLoop != loop) isLoop = loop

                alSourcePlay(source)
                checkError()
            } catch (failure: Throwable) {
                if (acquired) releaseSource()
                throw failure
            }
            playback++
            onEnd = end
            isPaused = false
            isPlaying = true
            AlSoundEngine.activate(this)
        }
    }

    private fun acquireSource() {
        val handle = alGenSources()
        check(handle != 0) { "OpenAL source allocation failed: ${alGetError()}" }
        try {
            alSourcei(handle, AL_BUFFER, checkOpen().id)
            if (space == SoundSpace.LISTENER_RELATIVE) alSourcei(handle, AL_SOURCE_RELATIVE, AL_TRUE)
            if (volume != 1f) alSourcef(handle, AL_GAIN, volume)
            if (pitch != 1f) alSourcef(handle, AL_PITCH, pitch)
            if (position != Vector3F.ZERO) alSource3f(handle, AL_POSITION, position.x, position.y, position.z)
            if (isLoop) alSourcei(handle, AL_LOOPING, AL_TRUE)
            checkError()
        } catch (failure: Throwable) {
            alDeleteSources(handle)
            throw failure
        }
        source = handle
    }

    private fun releaseSource() {
        if (source == 0) return
        // Deleting an OpenAL source stops playback and releases its reference to the attached buffer.
        alDeleteSources(source)
        source = 0
    }

    override fun stop() {
        synchronized(AlSoundEngine) {
            // Stop also cancels a completion already collected by the monitor but not yet dispatched.
            playback++
            onEnd = null
            if (!isPlaying && !isPaused) return

            releaseSource()
            isPlaying = false
            isPaused = false
            AlSoundEngine.deactivate(this)
            checkError()
        }
    }

    override fun pause() {
        synchronized(AlSoundEngine) {
            if (!isPlaying) return

            alSourcePause(source)
            checkError()
            // Pausing an already stopped native source is a no-op. The mixer can finish between
            // two monitor ticks, or between a pre-pause state check and the native pause itself.
            if (sourceState() == AL_STOPPED) {
                val callback = finishPlayback()
                AlSoundEngine.deactivate(this)
                if (callback != null) AlSoundEngine.queueCompletion(callback)
            } else {
                isPaused = true
                isPlaying = false
                AlSoundEngine.deactivate(this)
            }
        }
    }

    private fun sourceState(): Int = MemoryStack.stackPush().use { stack ->
        // The driver writes one ALint during this call. Avoid allocating an IntBuffer view per voice and poll.
        val address = stack.ncalloc(Int.SIZE_BYTES, 1, Int.SIZE_BYTES)
        nalGetSourcei(source, AL_SOURCE_STATE, address)
        memGetInt(address)
    }

    fun completion(): (() -> Unit)? {
        if (!isPlaying || sourceState() != AL_STOPPED) return null
        return finishPlayback()
    }

    private fun finishPlayback(): (() -> Unit)? {
        releaseSource()
        isPlaying = false
        val callback = onEnd ?: return null
        onEnd = null
        val completed = playback

        return {
            // Callbacks run outside the engine lock and may replace, stop or close other sounds in this batch.
            val deliver = synchronized(AlSoundEngine) { samples != null && playback == completed }
            if (deliver) callback(this)
        }
    }

    override fun close() {
        synchronized(AlSoundEngine) {
            if (samples == null) return

            try {
                stop()
            } finally {
                try {
                    release()
                } finally {
                    AlSoundEngine.unregister(this)
                }
            }
        }
    }

    private fun release() {
        try {
            releaseSource()
        } finally {
            isPlaying = false
            isPaused = false
            val owned = samples
            samples = null
            owned?.release()
        }
    }
}
