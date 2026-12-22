package arc.gltest

import arc.ArcObjectProvider

/** The render context also tracks Arc-level shader and texture bindings. */
internal fun withPassContext(test: () -> Unit) = withPbuffer {
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    AutoCloseable { NativeContext.releaseCurrent() }.use { test() }
}
