package arc.lighting

import arc.graphics.FeaturePolicy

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
