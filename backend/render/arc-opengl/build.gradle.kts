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
        val desktopTest by getting {
            kotlin.srcDir(rootProject.file("backend/render/gl-test/kotlin"))
            dependencies {
                compileOnly(libs.jspecify)
                implementation(libs.lwjgl.egl)
                runtimeOnly(projects.arcSdl)
                runtimeOnly(libs.logback)
                implementation("org.junit.jupiter:junit-jupiter:5.13.4")
                runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
            }
        }
        desktopMain.dependencies {
            runtimeOnly(projects.arcGlfw)
            implementation(libs.commonsIo)

            lwjglDesktop(libs.lwjgl.opengl)
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
