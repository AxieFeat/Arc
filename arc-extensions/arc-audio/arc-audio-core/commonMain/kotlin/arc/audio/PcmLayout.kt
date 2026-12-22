package arc.audio

/**
 * Channel layout for interleaved signed 16-bit PCM samples.
 *
 * @property channels Number of samples in a complete frame.
 */
enum class PcmLayout(val channels: Int) {

    /** One sample per frame. */
    MONO(1),

    /** Left then right sample for each frame. */
    STEREO(2)
}
