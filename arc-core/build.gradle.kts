import arc.build.wasmBrowser

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
    id("arc.ksp")
}

kotlin {
    wasmBrowser()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.io)
            api(libs.kotlinx.datetime)
            api(libs.korlibs.math.vector)
            api(libs.ditchoom.buffer)
            api(projects.arcAnnotations)

            implementation(libs.kotlinx.json)
            implementation(libs.kotlinx.coroutines)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }

        desktopMain.dependencies {
            api(libs.logging)
            api(libs.slf4j)
        }
    }
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
