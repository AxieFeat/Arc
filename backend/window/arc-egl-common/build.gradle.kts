import arc.build.lwjglDesktop

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        desktopMain.dependencies {
            api(projects.arcCommon)
            implementation(libs.lwjgl.egl)
        }
        desktopTest.dependencies {
            lwjglDesktop(libs.lwjgl.opengles)
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
