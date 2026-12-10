plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
    id("arc.ksp")
}

kotlin {
    sourceSets {
        desktopMain.dependencies {
            api(projects.arcGlfw)
            implementation(libs.lwjgl.egl)

            lwjglDesktop(libs.lwjgl.glfw)
        }
    }
}
