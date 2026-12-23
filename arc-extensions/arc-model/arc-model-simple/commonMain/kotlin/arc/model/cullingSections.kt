package arc.model

import arc.model.cube.Cube
import arc.model.group.ElementGroup
import kotlin.uuid.Uuid

/**
 * A face can be irreversibly removed only when its source cube and its occluder stay in the same transform space.
 * A cube instanced in more than one group is left untouched and cannot occlude a different group's only copy.
 */
internal fun cullingSections(cubes: List<Cube>, groups: List<ElementGroup>): Collection<List<Cube>> {
    if (groups.isEmpty()) return listOf(cubes)
    val owners = mutableMapOf<Uuid, Int>()
    for ((index, group) in groups.withIndex()) {
        for (id in group.cubes) {
            owners[id] = if (id in owners) MULTIPLE_GROUPS else index
        }
    }

    val sections = mutableMapOf<Int, MutableList<Cube>>()
    for (cube in cubes) {
        val owner = owners[cube.uuid] ?: UNGROUPED
        if (owner != MULTIPLE_GROUPS) {
            sections.getOrPut(owner) { mutableListOf() }.add(cube)
        }
    }
    return sections.values
}

private const val UNGROUPED = -1
private const val MULTIPLE_GROUPS = -2
