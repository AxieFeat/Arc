plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.arcExtensions.arcInput.arcInputCommon)
        }
        desktopMain.dependencies {
            api(projects.arcSdl)
        }
    }
}
