package arc.d3d

/**
 * One successful native library load per backend in this owning class loader.
 * A failed attempt is not cached; recursive entry cannot observe a partly loaded backend.
 */
internal class D3dLibraryCache(private val loadLibrary: (String) -> Unit) {

    private val states = mutableMapOf<String, State>()

    @Synchronized
    fun load(id: String) {
        when (states[id]) {
            State.LOADED -> return
            State.LOADING -> error("Recursive Direct3D library load for $id")
            null -> states[id] = State.LOADING
        }

        try {
            loadLibrary(id)
            states[id] = State.LOADED
        } catch (failure: Throwable) {
            states.remove(id)
            throw failure
        }
    }

    private enum class State {

        LOADING,
        LOADED
    }
}
