package arc.lighting

data class ShadowBudget(val resolution: Int, val cascades: Int, val point: Boolean, val spot: Boolean) {

    val maps = cascades + (if (point) 6 else 0) + (if (spot) 1 else 0)
    val bytes get() = resolution.toLong() * resolution * maps * 8

    init {
        require(cascades in 1..4 && resolution > 0)
    }

    fun fit(memory: Long, units: Int): ShadowBudget {
        var config = this
        while (config.maps > units || config.bytes > memory) {
            config = when {
                config.maps <= units && config.resolution > 64 -> config.copy(resolution = config.resolution / 2)
                config.point -> config.copy(point = false)
                config.cascades > 1 -> config.copy(cascades = config.cascades - 1)
                config.spot -> config.copy(spot = false)
                else -> error("Insufficient budget for one shadow map")
            }
        }
        return config
    }
}
