package arc.lighting

class Lighting {

    private val entries = mutableListOf<Light>()
    val lights: List<Light> get() = entries

    fun add(light: Light): Int {
        entries.add(light)
        return entries.lastIndex
    }

    operator fun set(index: Int, light: Light) {
        entries[index] = light
    }
}

fun lighting(block: Lighting.() -> Unit) = Lighting().apply(block)
