import arc.build.wasmBrowser

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    wasmBrowser()

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        commonMain.dependencies {
            api(projects.arcCommon)
            api(projects.arcExtensions.arcRenderer.arcRendererCore)
        }
    }
}
