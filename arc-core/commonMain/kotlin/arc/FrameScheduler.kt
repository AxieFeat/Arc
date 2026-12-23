package arc

/**
 * Schedules frames on the thread that owns the surface.
 */
fun interface FrameScheduler {

    /**
     * Registers one repeating callback. Closing the returned subscription stops delivery.
     * Callbacks must be serialized and may start before this function returns.
     *
     * @param callback Frame handler receiving each timestamp.
     *
     * @return Handle that cancels subsequent callbacks when closed.
     */
    fun schedule(callback: Callback): AutoCloseable

    /**
     * Receives a host tick even when no drawable is available.
     */
    fun interface Callback {

        /**
         * @param timeNanos Monotonic time in nanoseconds from a host-defined origin.
         */
        fun onFrame(timeNanos: Long)
    }
}
