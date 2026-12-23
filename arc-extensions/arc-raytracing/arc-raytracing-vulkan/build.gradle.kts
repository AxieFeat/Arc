plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        desktopMain.dependencies {
            api(projects.arcExtensions.arcRaytracing.arcRaytracingCommon)
            implementation(projects.arcVulkan)
            implementation(libs.lwjgl.vulkan)
            implementation(libs.lwjgl.shaderc)
        }
        desktopTest.dependencies {
            if (providers.gradleProperty("arc.vulkan.window").orElse("glfw").get() == "sdl") runtimeOnly(projects.arcSdl)
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("arc.vulkan.window", providers.gradleProperty("arc.vulkan.window").orElse("glfw").get())
    systemProperty("arc.vulkan.rays.test", providers.gradleProperty("arc.vulkan.rays.test").getOrElse("false"))
    systemProperty("arc.vulkan.pipeline.test", providers.gradleProperty("arc.vulkan.pipeline.test").getOrElse("false"))
    systemProperty("arc.vulkan.validation", providers.gradleProperty("arc.vulkan.validation").getOrElse("false"))
}
