package arc.webgl

/**
 * Ownership of native state between WebGL2 canvas frames. Both modes preserve the state touched
 * by uploads and allow only one open Arc frame per context. Do not issue raw GL calls inside it.
 */
enum class WebGlStateMode {

    /** Arc owns drawing state. Begin binds the required state without querying the driver; end need not restore it. */
    DEDICATED,

    /**
     * Borrow the canvas drawing buffer and restore touched bindings and raster state at end or close.
     * Pause transform feedback first and finish any host queries that should not include Arc's draws.
     */
    SHARED
}
