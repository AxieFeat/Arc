package arc.samples

import arc.input.CameraActions
import korlibs.math.geom.Vector2F

/**
 * One simulation step. Store resolved actions so a replay needs no window, layout or clock.
 */
internal data class CameraFrame(val deltaNanos: Long, val actions: CameraActions) {

    init {
        require(deltaNanos >= 0)
        require(actions.move.x.isFinite() && actions.move.y.isFinite())
        require(actions.look.x.isFinite() && actions.look.y.isFinite())
    }
}

internal object CameraRecording {

    private const val VERSION = "arc-camera-v1"

    fun encode(frames: List<CameraFrame>) = buildString {
        appendLine(VERSION)

        for ((delta, actions) in frames) {
            val (move, look, captured) = actions
            appendLine("$delta ${move.x} ${move.y} ${look.x} ${look.y} $captured")
        }
    }

    @Suppress("MagicNumber")
    fun decode(text: String): List<CameraFrame> {
        val lines = text.trimEnd().lines()
        require(lines.first() == VERSION) { "Unsupported camera recording" }

        return lines.drop(1).map { line ->
            val fields = line.split(' ')
            require(fields.size == 6) { "Invalid camera frame" }

            val move = Vector2F(fields[1].toFloat(), fields[2].toFloat())
            val look = Vector2F(fields[3].toFloat(), fields[4].toFloat())
            CameraFrame(fields[0].toLong(), CameraActions(move, look, fields[5].toBooleanStrict()))
        }
    }
}
