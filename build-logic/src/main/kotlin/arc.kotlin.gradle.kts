import arc.gradle.extensions.ArcExtension

/**
 * Base Gradle convention plugin for modules.
 */

plugins {
    id("arc.base")
    kotlin("jvm")
}

val arc = extensions.getByType<ArcExtension>()

kotlin {
    jvmToolchain(arc.jvmVersion.get())
}
