package arc.gles.shader

import org.lwjgl.opengles.GLES30 as GL

/**
 * Block indices belong to a linked program, but indexed UBO bindings belong to the context.
 * Retain borrowed buffer objects, not raw names: names may be reused after deletion.
 */
internal class GlesUniformBlocks {

    private class Binding(val block: Int, val minimumSize: Int, var buffer: GlesUniformBuffer)

    private val slots = mutableMapOf<String, Int>()
    private val bindings = ArrayList<Binding>()

    fun upload(program: Int, name: String, buffer: GlesUniformBuffer) {
        val id = buffer.checkedId()
        val slot = slots.getOrPut(name) { findSlot(program, name, buffer) }
        if (slot < 0) return

        val binding = bindings[slot]
        require(buffer.size >= binding.minimumSize) { "Uniform block $name needs at least ${binding.minimumSize} bytes" }
        binding.buffer = buffer
        if (GL.glGetInteger(GL.GL_CURRENT_PROGRAM) == program) {
            preserveGenericBinding { GL.glBindBufferBase(GL.GL_UNIFORM_BUFFER, slot, id) }
        }
    }

    private fun findSlot(program: Int, name: String, buffer: GlesUniformBuffer): Int {
        val block = GL.glGetUniformBlockIndex(program, name)
        if (block == GL.GL_INVALID_INDEX) return -1
        val existing = bindings.indexOfFirst { it.block == block }
        if (existing >= 0) return existing

        val minimum = GL.glGetActiveUniformBlocki(program, block, GL.GL_UNIFORM_BLOCK_DATA_SIZE)
        require(buffer.size >= minimum) { "Uniform block $name needs at least $minimum bytes" }
        val slot = bindings.size
        check(slot < GL.glGetInteger(GL.GL_MAX_UNIFORM_BUFFER_BINDINGS)) { "No uniform binding point available for $name" }
        GL.glUniformBlockBinding(program, block, slot)
        bindings.add(Binding(block, minimum, buffer))
        return slot
    }

    fun validateBorrows() {
        // Validate every borrow before switching the program or mutating any indexed bindings.
        for (index in bindings.indices) {
            bindings[index].buffer.checkedId()
        }
    }

    fun bindValidated() {
        if (bindings.isEmpty()) return
        preserveGenericBinding {
            for (slot in bindings.indices) {
                GL.glBindBufferBase(GL.GL_UNIFORM_BUFFER, slot, bindings[slot].buffer.id)
            }
        }
    }

    private inline fun preserveGenericBinding(block: () -> Unit) {
        val previous = GL.glGetInteger(GL.GL_UNIFORM_BUFFER_BINDING)
        try {
            block()
        } finally {
            GL.glBindBuffer(GL.GL_UNIFORM_BUFFER, previous)
        }
    }

    fun clear() {
        slots.clear()
        bindings.clear()
    }
}
