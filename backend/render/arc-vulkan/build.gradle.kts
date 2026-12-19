import arc.build.LwjglPlatform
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
            // Vulkan.preload() uses GLFW by default. Other window drivers can replace it.
            runtimeOnly(projects.arcGlfw)

            // Natives of Vulkan exist only for macOS.
            lwjglDesktop(libs.lwjgl.vulkan, LwjglPlatform.MACOS_ARM64, LwjglPlatform.MACOS)

            lwjglDesktop(libs.lwjgl.shaderc)
            lwjglDesktop(libs.lwjgl.vma)
        }
        desktopTest.dependencies {
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("arc.vulkan.test", providers.gradleProperty("arc.vulkan.test").getOrElse("false"))
    systemProperty("arc.vulkan.validation", providers.gradleProperty("arc.vulkan.validation").getOrElse("false"))
}
