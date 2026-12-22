plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        desktopMain.get().resources.srcDir(layout.buildDirectory.dir("generated/native"))
        desktopMain.dependencies {
            api(projects.arcD3dCommon)
        }
    }
}

apply(from = "../d3d.gradle.kts")
apply(from = "../d3d-tests.gradle.kts")
