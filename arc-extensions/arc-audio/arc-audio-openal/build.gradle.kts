import arc.build.lwjglDesktop

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.ksp")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.arcExtensions.arcAudio.arcAudioCore)
        }
        desktopMain.dependencies {
            lwjglDesktop(libs.lwjgl.lib)
            lwjglDesktop(libs.lwjgl.openal)
            lwjglDesktop(libs.lwjgl.stb)
        }
        desktopTest.dependencies {
            implementation(projects.arcCommon)
            implementation(kotlin("test"))
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    environment("ALSOFT_DRIVERS", "null")
}
