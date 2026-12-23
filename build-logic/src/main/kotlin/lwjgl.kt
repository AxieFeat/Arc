package arc.build

import org.gradle.api.artifacts.dsl.DependencyHandler
import org.gradle.api.provider.Provider
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.jetbrains.kotlin.gradle.plugin.KotlinDependencyHandler

/**
 * This function allows adding LWJGL dependencies along with their platform-specific natives.
 *
 * @param depend The LWJGL dependency to add.
 * @param platform The platforms for which to include natives. Defaults to all supported platforms.
 */
fun DependencyHandler.lwjgl(
    depend: Provider<MinimalExternalModuleDependency>,
    vararg platform: LwjglPlatform = LwjglPlatform.entries.toTypedArray()
) {
    add("implementation", depend)

    platform.forEach {
        add(depend, it)
    }
}

private fun DependencyHandler.add(depend: Provider<MinimalExternalModuleDependency>, platform: LwjglPlatform) {
    add("implementation", variantOf(depend) { classifier(platform.classifier) })
}

/**
 * Adds an LWJGL dependency and its selected native classifiers to this Kotlin source set.
 *
 * @param depend LWJGL module to add.
 * @param platform Platforms whose native binaries are needed at run time.
 */
fun KotlinDependencyHandler.lwjglDesktop(
    depend: Provider<MinimalExternalModuleDependency>,
    vararg platform: LwjglPlatform = LwjglPlatform.entries.toTypedArray()
) {
    implementation(depend)
    platform.forEach {
        implementation(project.dependencies.variantOf(depend) { classifier(it.classifier) })
    }
}
