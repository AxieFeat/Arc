import arc.build.lwjglDesktop

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
    id("arc.ksp")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.arcCommon)
        }
        desktopMain.dependencies {
            runtimeOnly(projects.arcEgl)
            implementation(libs.commonsIo)

            lwjglDesktop(libs.lwjgl.opengles)
        }
    }
}
