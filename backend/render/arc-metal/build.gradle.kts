plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        iosMain.dependencies {
            api(projects.arcCommon)
        }
        iosTest.dependencies { implementation(kotlin("test")) }
    }
}
