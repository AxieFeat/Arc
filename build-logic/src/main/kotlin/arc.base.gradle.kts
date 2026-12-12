import arc.gradle.extensions.ArcExtension

/**
 * Base Gradle convention plugin for modules. It's created for configuring jvmVersion of Jvm and Multiplatform plugin by one property.
 */
val arc = extensions.create<ArcExtension>("arc")

// Sets default JVM version from gradle property if not set.
if (!arc.jvmVersion.isPresent) {
    arc.jvmVersion.convention(
        rootProject.findProperty("jvmVersion")?.toString()?.toIntOrNull()
            ?: throw IllegalStateException("JVM version not specified")
    )
}
