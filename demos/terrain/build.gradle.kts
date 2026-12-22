plugins {
    id("arc.base")
}

val window = providers.gradleProperty("arc.window").getOrElse("sdl")

if (window == "sdl" || window == "auto") {
    configurations.named("runtimeClasspath") {
        exclude(module = "arc-glfw")
        exclude(module = "lwjgl-glfw")
        exclude(module = "arc-egl")
    }
}

dependencies {
    implementation(project(":demos:controls"))
    implementation(libs.gson)
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
    implementation(project(":demos:voxel-runtime"))
    implementation(projects.arcExtra)
    implementation(projects.arcExtensions.arcInput.arcInputCommon)
    implementation(projects.arcExtensions.arcModel.arcModelSimple)
    implementation(projects.arcExtensions.arcLighting.arcLightingCommon)
    implementation(projects.arcExtensions.arcFont.arcFontSimple)
    implementation("de.articdive:jnoise-pipeline:4.1.0")
    implementation(libs.fastutil)
}

tasks.test { useJUnitPlatform() }
