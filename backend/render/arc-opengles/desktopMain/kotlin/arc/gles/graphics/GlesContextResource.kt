package arc.gles.graphics

import arc.graphics.ContextResource

internal abstract class GlesContextResource : ContextResource {

    final override val resourceGeneration = GlesContextIdentity.current().also { check(it != 0L) { "An GLES context must be current" } }
    private val owner = Thread.currentThread()

    protected fun isCurrentContext(): Boolean {
        check(Thread.currentThread() === owner) { "Graphics resource operations require the creating thread" }
        return GlesContextIdentity.current() == resourceGeneration
    }

    protected fun requireCurrentContext() {
        check(Thread.currentThread() === owner) { "Graphics resource operations require the creating thread" }
        check(isCurrentContext()) { "Graphics resource belongs to an old or missing context; recreate it for the current generation" }
    }
}
