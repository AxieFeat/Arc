package arc.audio

import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.openal.AL
import org.lwjgl.openal.AL10.AL_FORMAT_MONO16
import org.lwjgl.openal.AL10.AL_FORMAT_STEREO16
import org.lwjgl.openal.AL10.AL_NO_ERROR
import org.lwjgl.openal.AL10.AL_ORIENTATION
import org.lwjgl.openal.AL10.AL_POSITION
import org.lwjgl.openal.AL10.alGetError
import org.lwjgl.openal.AL10.alListener3f
import org.lwjgl.openal.AL10.alListenerfv
import org.lwjgl.openal.ALC
import org.lwjgl.openal.ALC10.alcCloseDevice
import org.lwjgl.openal.ALC10.alcCreateContext
import org.lwjgl.openal.ALC10.alcDestroyContext
import org.lwjgl.openal.ALC10.alcMakeContextCurrent
import org.lwjgl.openal.ALC10.alcOpenDevice
import org.lwjgl.system.MemoryUtil.NULL
import java.nio.ByteBuffer
import java.nio.IntBuffer
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

internal object AlSoundEngine : SpatialSoundEngine {

    private const val POLL_MS = 10L

    private val logger = KotlinLogging.logger {}
    private val sounds = mutableSetOf<AlSound>()
    private val active = mutableSetOf<AlSound>()
    private val orientation = FloatArray(6)
    private var device: Long = NULL
    private var context: Long = NULL
    private var monitor: ScheduledExecutorService? = null

    override val playing: Set<Sound>
        get() = synchronized(this) { active.toSet() }

    @Volatile
    override var isLoaded = false
        private set

    override val supportsPcm16: Boolean get() = true

    @Synchronized
    override fun setListener(pose: ListenerPose) {
        check(isLoaded) { "Start the sound engine before setting the listener" }
        val (position, forward, up) = pose
        orientation[0] = forward.x
        orientation[1] = forward.y
        orientation[2] = forward.z
        orientation[3] = up.x
        orientation[4] = up.y
        orientation[orientation.lastIndex] = up.z
        alListener3f(AL_POSITION, position.x, position.y, position.z)
        alListenerfv(AL_ORIENTATION, orientation)
        val error = alGetError()
        check(error == AL_NO_ERROR) { "OpenAL listener update failed: $error" }
    }

    override fun createPcm16(samples: ShortArray, sampleRate: Int, layout: PcmLayout): Sound {
        require(sampleRate > 0) { "PCM sample rate must be positive" }
        require(samples.isNotEmpty() && samples.size % layout.channels == 0) { "Expected complete PCM frames" }
        require(samples.size <= Int.MAX_VALUE / Short.SIZE_BYTES) { "PCM buffer exceeds the OpenAL byte limit" }
        val format = when (layout) {
            PcmLayout.MONO -> AL_FORMAT_MONO16
            PcmLayout.STEREO -> AL_FORMAT_STEREO16
        }
        return AlSound(samples, format, sampleRate)
    }

    @Synchronized
    override fun start() {
        if (isLoaded) return

        device = alcOpenDevice(null as ByteBuffer?)
        check(device != NULL) { "Failed to open OpenAL device" }

        try {
            context = alcCreateContext(device, null as IntBuffer?)
            check(context != NULL && alcMakeContextCurrent(context)) { "Failed to activate OpenAL context" }
            AL.createCapabilities(ALC.createCapabilities(device))

            val executor = Executors.newSingleThreadScheduledExecutor { task ->
                Thread(task, "Arc OpenAL").apply { isDaemon = true }
            }
            monitor = executor
            executor.scheduleWithFixedDelay(::poll, POLL_MS, POLL_MS, TimeUnit.MILLISECONDS)
            isLoaded = true
        } finally {
            if (!isLoaded) release()
        }
    }

    private fun poll() {
        val completed = synchronized(this) {
            if (!isLoaded || active.isEmpty()) return
            var callbacks: MutableList<() -> Unit>? = null
            val iterator = active.iterator()
            while (iterator.hasNext()) {
                val sound = iterator.next()
                val callback = sound.completion()
                if (!sound.isPlaying) iterator.remove()
                if (callback != null) {
                    if (callbacks == null) callbacks = mutableListOf()
                    callbacks.add(callback)
                }
            }
            callbacks
        } ?: return

        // User callbacks may start another sound or close the device.
        for (callback in completed) {
            deliver(callback)
        }
    }

    fun queueCompletion(callback: () -> Unit) {
        // Called with the engine lock held. Preserve monitor-thread delivery if a control operation
        // notices the native completion first; the callback rechecks its playback token on dispatch.
        checkNotNull(monitor).execute { deliver(callback) }
    }

    private fun deliver(callback: () -> Unit) {
        try {
            callback()
        } catch (failure: Exception) {
            logger.error(failure) { "Sound completion callback failed" }
        }
    }

    fun register(sound: AlSound) {
        sounds.add(sound)
    }

    fun unregister(sound: AlSound) {
        active.remove(sound)
        sounds.remove(sound)
    }

    fun activate(sound: AlSound) {
        active.add(sound)
    }

    fun deactivate(sound: AlSound) {
        active.remove(sound)
    }

    @Synchronized
    override fun stop() {
        if (!isLoaded) return

        var failure: Throwable? = null
        for (sound in sounds.toList()) {
            val cleanup = runCatching { sound.close() }.exceptionOrNull() ?: continue
            if (failure == null) failure = cleanup else if (cleanup !== failure) failure.addSuppressed(cleanup)
        }

        isLoaded = false
        val cleanup = runCatching { release() }.exceptionOrNull()
        if (cleanup != null) {
            if (failure == null) throw cleanup
            if (cleanup !== failure) failure.addSuppressed(cleanup)
        }
        failure?.let { throw it }
    }

    private fun release() {
        monitor?.shutdown()
        monitor = null
        if (context != NULL) {
            alcMakeContextCurrent(NULL)
            alcDestroyContext(context)
            context = NULL
        }

        alcCloseDevice(device)
        device = NULL
    }

    @Synchronized
    override fun stopAll() {
        for (sound in sounds) {
            sound.stop()
        }
    }

    override fun stop(sound: Sound) {
        sound.stop()
    }

    override fun play(sound: Sound) {
        sound.play()
    }

    override fun pause(sound: Sound) {
        sound.pause()
    }

    object Provider : SoundEngine.Provider {

        override fun provide(): SoundEngine {
            return AlSoundEngine
        }
    }
}
