package arc.graphics

import arc.annotations.InternalApi
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat

/**
 * Owns an uploaded buffer and its legacy VAO. Configuring attributes affects only the new VAO
 * and the current array-buffer binding; no viewport, texture unit or pipeline state is touched.
 */
@InternalApi
class ImmediateVertexArray<T : VertexBuffer>(
    private val commands: Commands<T>,
    private val current: () -> Boolean,
    upload: () -> T,
) : AutoCloseable {

    /** The buffer owned and released together with this VAO. */
    val data = upload()

    private var name = 0
    private var closed = false

    init {
        try {
            check(current()) { "Graphics context changed during vertex upload" }
            name = commands.create()
            check(name != 0) { "Could not create vertex array" }
            if (!commands.configureNamed(name, data)) configureBound()
        } catch (failure: Throwable) {
            preserving(failure) { close() }
            throw failure
        }
    }

    private fun configureBound() {
        val previousArray = commands.array()
        val previousBuffer = commands.buffer()
        restoring({ commands.bindArray(previousArray) }) {
            restoring({ commands.bindBuffer(previousBuffer) }) {
                commands.bindArray(name)
                data.bind()
                commands.attributes(data.format)
            }
        }
    }

    /** Binds the owned VAO. The backend checks thread and context identity before calling. */
    fun bind() {
        check(!closed) { "Vertex array is closed" }
        commands.bindArray(name)
    }

    /** Checks the owner before changing state; stale native names are never deleted in another context. */
    override fun close() {
        if (closed) return
        val deleteNative = current()
        closed = true
        data.use {
            if (deleteNative && name != 0) commands.delete(name)
        }
    }

    /** All commands operate on the backend's current context. Attribute configuration reads a frozen format. */
    interface Commands<in T : VertexBuffer> {

        fun array(): Int
        fun buffer(): Int
        fun create(): Int

        /** Configures the new VAO without touching host bindings, or returns false to request bound setup. */
        fun configureNamed(name: Int, data: T): Boolean = false

        fun bindArray(name: Int)
        fun bindBuffer(name: Int)
        fun attributes(format: VertexFormat)
        fun delete(name: Int)
    }

    private companion object {

        inline fun restoring(restore: () -> Unit, run: () -> Unit) {
            try {
                run()
            } catch (failure: Throwable) {
                preserving(failure, restore)
                throw failure
            }
            restore()
        }

        inline fun preserving(primary: Throwable, release: () -> Unit) {
            try {
                release()
            } catch (failure: Throwable) {
                primary.addSuppressed(failure)
            }
        }
    }
}
