plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.ksp")
}

arc {
    targets {
        desktop()
    }
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.arcExtensions.arcAudio.arcAudioCore)
        }
        desktopMain.dependencies {
            lwjglDesktop(libs.lwjgl.openal)
            lwjglDesktop(libs.lwjgl.stb)
        }
    }
}
