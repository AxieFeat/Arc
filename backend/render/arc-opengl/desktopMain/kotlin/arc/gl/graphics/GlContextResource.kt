package arc.gl.graphics

import arc.graphics.ContextResource

internal abstract class GlContextResource : ContextResource {

    final override val resourceGeneration = GlContextIdentity.current().also { check(it != 0L) { "An OpenGL context must be current" } }
    private val owner = Thread.currentThread()

    protected fun isCurrentContext(): Boolean {
        check(Thread.currentThread() === owner) { "Graphics resource operations require the creating thread" }
        return GlContextIdentity.current() == resourceGeneration
    }

    protected fun requireCurrentContext() {
        check(Thread.currentThread() === owner) { "Graphics resource operations require the creating thread" }
        check(isCurrentContext()) { "Graphics resource belongs to an old or missing context; recreate it for the current generation" }
    }
}
