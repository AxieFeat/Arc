import arc.build.wasmBrowser

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    wasmBrowser()

    sourceSets {
        commonMain.dependencies {
            api(projects.arcExtensions.arcRenderer.arcRendererCommon)
        }
        desktopTest.dependencies {
            implementation(kotlin("test"))
            implementation(projects.arcOpengl)
            implementation(projects.arcSdl)
            implementation(libs.lwjgl.opengl)
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
