package arc.d3d

/**
 * Native Direct3D keeps ownership in OS-thread-local storage (including retained JNI calls).
 * A virtual Java thread can resume on a different carrier despite retaining its Java identity.
 */
internal fun d3dRenderThread(): Thread {
    val thread = Thread.currentThread()
    check(!thread.isVirtual) { "Direct3D requires a platform render thread" }

    return thread
}
