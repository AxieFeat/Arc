package arc.gradle.extensions

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Project
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * Configuration for arc.multiplatform convention plugin.
 */
open class ArcTargetsExtension(
    private val kotlin: KotlinMultiplatformExtension,
    private val project: Project
) {

    fun desktop() {
        kotlin.jvm("desktop")
    }

    fun js() {
        kotlin.js {
            browser()
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    fun wasm() {
        kotlin.wasmJs {
            browser()
        }
    }

    /**
     * Register all Linux targets at once.
     */
    fun linux() {
        linuxX64()
        linuxArm64()
    }

    fun linuxX64() { kotlin.linuxX64() }

    fun linuxArm64() { kotlin.linuxArm64() }

    fun windows() {
        kotlin.mingwX64()
    }

    /**
     * Register all macOS targets at once.
     */
    fun macos() {
        macosX64()
        macosArm64()
    }

    fun macosX64() { kotlin.macosX64() }

    fun macosArm64() { kotlin.macosArm64() }

    fun android() {
        project.pluginManager.apply("com.android.kotlin.multiplatform.library")

        kotlin.targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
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
    }

    /**
     * Register all iOS targets at once.
     */
    fun ios() {
        iosArm64()
        iosSimulatorArm64()
        iosX64()
    }

    fun iosArm64() { kotlin.iosArm64() }

    fun iosSimulatorArm64() { kotlin.iosSimulatorArm64() }

    fun iosX64() { kotlin.iosX64() }

}
