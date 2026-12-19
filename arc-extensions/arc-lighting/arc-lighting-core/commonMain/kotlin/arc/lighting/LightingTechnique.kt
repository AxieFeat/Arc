package arc.lighting

import arc.graphics.FeaturePolicy

enum class LightingTechnique {

    AUTO,
    FORWARD,
    FORWARD_PLUS,
    CLUSTERED,
    DEFERRED
}

private const val DEFAULT_BUDGET = 64L * 1024 * 1024

data class LightingRequest(
    val technique: LightingTechnique = LightingTechnique.AUTO,
    val policy: FeaturePolicy = FeaturePolicy.AUTO,
    val budget: Long = DEFAULT_BUDGET,
    val capacity: Int = 64,
    val slices: Int = 16
) {

    init {
        require(budget >= 0 && capacity in 1..65535 && slices in 1..256)
    }
}

data class LightingPlan(val technique: LightingTechnique, val bytes: Long, val reason: String)
