import arc.build.wasmBrowser

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    wasmBrowser()

    sourceSets {
        commonMain.dependencies {
            api(projects.arcExtensions.arcRenderer.arcRendererCommon)
        }
    }
}
