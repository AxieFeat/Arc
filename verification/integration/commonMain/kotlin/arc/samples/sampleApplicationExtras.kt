package arc.samples

import arc.Application
import arc.ArcObjectProvider

/**
 * Register the common factories before loading the host's rendering backend.
 *
 * @param preload Initialization hook executed before the application starts.
 *
 * @return Application configured for the requested sample.
 */
internal fun createApplication(preload: () -> Unit): Application {
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    preload()

    return Application.find()
}
