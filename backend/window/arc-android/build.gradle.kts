plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            api(projects.arcCommon)
            implementation(libs.kotlinx.coroutines)
        }
    }
}
