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
        desktopMain.dependencies {
            implementation(libs.fastutil)
            implementation(libs.oshi)
            implementation(libs.jspecify)

            lwjglDesktop(libs.lwjgl.lib)
            lwjglDesktop(libs.lwjgl.stb)
        }
    }
}
