import arc.gradle.extensions.ArcExtension
import arc.gradle.extensions.ArcTargetsExtension
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

plugins {
    id("arc.base")
    kotlin("multiplatform")
}

val arc = extensions.getByType<ArcExtension>()
val kotlin = extensions.getByType<KotlinMultiplatformExtension>()

arc.extensions.create<ArcTargetsExtension>(
    "targets",
    kotlin
)

kotlin {
    jvmToolchain(arc.jvmVersion.get())

    sourceSets {

        configureEach {
            kotlin.setSrcDirs(listOf("$name/kotlin"))
            resources.setSrcDirs(listOf("$name/resources"))
        }
    }
}
