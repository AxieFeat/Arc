plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
    id("arc.ksp")
}

arc {
    targets {
        desktop()
    }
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
