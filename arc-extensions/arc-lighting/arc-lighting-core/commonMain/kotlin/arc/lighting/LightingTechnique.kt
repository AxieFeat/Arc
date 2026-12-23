package arc.lighting

enum class LightingTechnique {

    AUTO,
    FORWARD,
    FORWARD_PLUS,
    CLUSTERED,
    DEFERRED
}

internal const val DEFAULT_BUDGET = 64L * 1024 * 1024
