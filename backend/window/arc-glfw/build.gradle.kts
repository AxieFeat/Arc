import arc.build.lwjglDesktop

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
    id("arc.ksp")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.arcCommon)
        }
        desktopMain.dependencies {
            lwjglDesktop(libs.lwjgl.glfw)
        }
        desktopTest.dependencies {
            runtimeOnly(libs.logback)
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // These tests initialize the GLFW null platform, which never calls Cocoa.
    systemProperty("org.lwjgl.glfw.checkThread0", false)
}
