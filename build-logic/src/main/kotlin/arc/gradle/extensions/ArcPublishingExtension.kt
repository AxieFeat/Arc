package arc.gradle.extensions

import org.gradle.api.provider.Property

/**
 * Configuration for arc.publishing convention plugin.
 */
abstract class ArcPublishingExtension {

    /**
     * Is plugin should be enabled.
     */
    abstract val enabled: Property<Boolean>

    /**
     * Is current project should publish to snapshots.
     */
    abstract val snapshots: Property<Boolean>

    /**
     * Is current project should publish to releases.
     */
    abstract val releases: Property<Boolean>

}
