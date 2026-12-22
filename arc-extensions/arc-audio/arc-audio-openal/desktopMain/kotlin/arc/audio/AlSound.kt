package arc.audio

import korlibs.math.geom.Vector3F
import org.lwjgl.openal.AL10.AL_BUFFER
import org.lwjgl.openal.AL10.AL_FALSE
import org.lwjgl.openal.AL10.AL_GAIN
import org.lwjgl.openal.AL10.AL_LOOPING
import org.lwjgl.openal.AL10.AL_NO_ERROR
import org.lwjgl.openal.AL10.AL_PITCH
import org.lwjgl.openal.AL10.AL_POSITION
import org.lwjgl.openal.AL10.AL_SOURCE_STATE
import org.lwjgl.openal.AL10.AL_STOPPED
import org.lwjgl.openal.AL10.AL_TRUE
import org.lwjgl.openal.AL10.alBufferData
import org.lwjgl.openal.AL10.alDeleteBuffers
import org.lwjgl.openal.AL10.alDeleteSources
import org.lwjgl.openal.AL10.alGenBuffers
import org.lwjgl.openal.AL10.alGenSources
import org.lwjgl.openal.AL10.alGetError
import org.lwjgl.openal.AL10.alGetSourcei
import org.lwjgl.openal.AL10.alSource3f
import org.lwjgl.openal.AL10.alSourcePause
import org.lwjgl.openal.AL10.alSourcePlay
import org.lwjgl.openal.AL10.alSourcef
import org.lwjgl.openal.AL10.alSourcei
import java.nio.ShortBuffer

internal class AlSound private constructor(upload: (Int) -> Unit) : Sound {

    private var buffer = 0
    private var source = 0
    private var onEnd: (Sound.() -> Unit)? = null
    private var playback = 0L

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
                buffer = alGenBuffers()
                check(buffer != 0) { "OpenAL buffer allocation failed: ${alGetError()}" }
                upload(buffer)
                checkError()

                AlSoundEngine.register(this)
            } catch (failure: Throwable) {
                release()
                throw failure
            }
        }
    }

    constructor(pcm: ShortBuffer, format: Int, sampleRate: Int) : this({ buffer -> alBufferData(buffer, format, pcm, sampleRate) })

    constructor(pcm: ShortArray, format: Int, sampleRate: Int) : this({ buffer -> alBufferData(buffer, format, pcm, sampleRate) })

    private fun checkError() {
        val error = alGetError()
        check(error == AL_NO_ERROR) { "OpenAL error $error" }
    }

    private fun checkOpen() {
        check(buffer != 0) { "Sound is closed" }
    }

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
            alSourcei(handle, AL_BUFFER, buffer)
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
            isPaused = true
            isPlaying = false
            AlSoundEngine.deactivate(this)
        }
    }

    fun completion(): (() -> Unit)? {
        if (!isPlaying || alGetSourcei(source, AL_SOURCE_STATE) != AL_STOPPED) return null

        releaseSource()
        isPlaying = false
        val callback = onEnd ?: return null
        onEnd = null
        val completed = playback

        return {
            // Callbacks run outside the engine lock and may replace, stop or close other sounds in this batch.
            val deliver = synchronized(AlSoundEngine) { buffer != 0 && playback == completed }
            if (deliver) callback(this)
        }
    }

    override fun close() {
        synchronized(AlSoundEngine) {
            if (buffer == 0) return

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
            try {
                if (buffer != 0) alDeleteBuffers(buffer)
            } finally {
                buffer = 0
            }
        }
    }
}
