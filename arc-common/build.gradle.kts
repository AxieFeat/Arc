import arc.build.lwjglDesktop
import arc.build.wasmBrowser

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
    id("arc.ksp")
}

kotlin {
    wasmBrowser()

    sourceSets {
        commonMain.dependencies {
            api(projects.arcCore)

            implementation(libs.kotlinx.coroutines)
        }
        wasmJsTest.dependencies {
            implementation(kotlin("test"))
        }
        desktopTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
        desktopMain.dependencies {
            implementation(libs.fastutil)
            implementation(libs.oshi)
            implementation(libs.jspecify)

            lwjglDesktop(libs.lwjgl.lib)
            lwjglDesktop(libs.lwjgl.stb)
        }
    }
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
