import arc.build.wasmBrowser

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.ksp")
}

kotlin {
    wasmBrowser()

    sourceSets {
        commonMain.dependencies {
            api(projects.arcCore)
        }
    }
}
