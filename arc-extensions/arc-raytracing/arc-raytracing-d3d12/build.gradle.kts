plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        desktopMain.dependencies {
            api(projects.arcExtensions.arcRaytracing.arcRaytracingCommon)
            implementation(projects.arcD3dCommon)
        }
    }
}
