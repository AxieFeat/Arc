import arc.build.lwjglDesktop

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
    id("arc.ksp")
}

kotlin {
    sourceSets {
        desktopMain.dependencies {
            implementation(projects.arcEglCommon)
            implementation(libs.lwjgl.egl)
            api(projects.arcGlfw)

            lwjglDesktop(libs.lwjgl.glfw)
        }
    }
}
