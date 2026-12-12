package arc.gradle.extensions

import org.gradle.api.plugins.ExtensionAware
import org.gradle.api.provider.Property

/**
 * Configuration for arc.base convention plugin.
 */
abstract class ArcExtension : ExtensionAware {

    /**
     * Version of JVM for project.
     */
    abstract val jvmVersion: Property<Int>
}
