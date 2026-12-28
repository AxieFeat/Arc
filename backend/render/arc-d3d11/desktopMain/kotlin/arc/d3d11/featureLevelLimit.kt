package arc.d3d11

@Suppress("MagicNumber") // Direct3D feature-level constants.
internal fun featureLevelLimit(): Int = when (val value = System.getProperty("arc.d3d11.maxFeatureLevel", "11.1")) {
    "11.1" -> 0xb100
    "11.0" -> 0xb000
    "10.1" -> 0xa100
    "10.0" -> 0xa000
    else -> error("Unsupported Direct3D 11 feature level $value")
}
