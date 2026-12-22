import arc.build.wasmBrowser

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    wasmBrowser()

    sourceSets {
        wasmJsMain.dependencies {
            api(projects.arcCommon)
            implementation(libs.kotlinx.coroutines)
        }
        wasmJsTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutinesTest)
        }
    }
}
