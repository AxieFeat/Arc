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
            api(projects.arcCore)
            api(projects.arcExtensions.arcInput.arcInputCore)
        }
    }
}
