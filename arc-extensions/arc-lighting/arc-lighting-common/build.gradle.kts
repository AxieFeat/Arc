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
            api(projects.arcCommon)
            api(projects.arcExtensions.arcLighting.arcLightingCore)
            api(projects.arcExtensions.arcRenderer.arcRendererCommon)
        }
    }
}
