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
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}


tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
