import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget

plugins {
    kotlin("multiplatform")
}

val localDesktop = gradle.extra["arc.localDesktopProfile"] == true
val hasCommonSources = hasKotlinSources("commonMain")
val hasSharedIosSources = hasCommonSources ||
    listOf("nativeMain", "appleMain", "iosMain").any { hasKotlinSources(it) }

if (!localDesktop && (hasCommonSources || hasKotlinSources("androidMain"))) {
    pluginManager.apply("com.android.kotlin.multiplatform.library")
}

kotlin {
    jvmToolchain(
        rootProject.findProperty("javaVersion").toString().toIntOrNull()
            ?: throw IllegalStateException("Java version not specified")
    )

    if (hasCommonSources || hasKotlinSources("desktopMain")) {
        jvm("desktop")
    }

    targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
        // Autogeneration namespace via gradle project path
        // :arc-core -> arc.engine.arc_core
        // :arc-extensions:arc-model:arc-model-core -> arc.engine.arc_extensions.arc_model.arc_model_core
        // ...etc
        namespace = "arc.engine." + project.path
            .removePrefix(":")
            .replace(':', '.')
            .replace('-', '_')
        compileSdk = 36
        minSdk = 24
    }

    if (!localDesktop) {
        if (hasSharedIosSources || hasKotlinSources("iosArm64Main")) {
            iosArm64()
        }
        if (hasSharedIosSources || hasKotlinSources("iosSimulatorArm64Main")) {
            iosSimulatorArm64()
        }
        if (hasSharedIosSources || hasKotlinSources("iosX64Main")) {
            iosX64()
        }
    }

    sourceSets {

        configureEach {
            kotlin.setSrcDirs(listOf("$name/kotlin"))
            resources.setSrcDirs(listOf("$name/resources"))
        }
    }
}

private fun Project.hasKotlinSources(sourceSetName: String): Boolean =
    !fileTree("$sourceSetName/kotlin") { include("**/*.kt") }.isEmpty
