package arc

import arc.annotations.InternalApi

/**
 * Optional engine implementation admission for closing an owned application.
 * A refusal must occur before any lifetime or public application state is released.
 */
@InternalApi
interface DriverCloseAdmission {

    /**
     * Side-effect-free check for an observed active runtime or driver lifetime.
     * Returning permits the caller to begin cleanup; this is not an application query API.
     *
     * @throws IllegalStateException If the current caller cannot release the active resources.
     */
    @Throws(IllegalStateException::class)
    fun checkCloseAdmission()
}
