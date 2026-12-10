import org.gradle.api.Project

/**
 * Convention plugin for modules that use the KSP annotation processor.
 *
 * Adds the `arc-annotation-processor` project as a KSP.
 *
 * It will be skipped, if `skipKsp` property is set to "true".
 */

if(!isKspSkipped()) {
    pluginManager.apply("com.google.devtools.ksp")

    val kspConfiguration = if (pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform")) "kspDesktop" else "ksp"
    configurations.matching { it.name == kspConfiguration }.configureEach {
        project.dependencies.add(name, project(":arc-annotation-processor"))
    }
}

private fun Project.isKspSkipped(): Boolean =
    findProperty("skipKsp")?.toString()?.equals("true", ignoreCase = true) == true
