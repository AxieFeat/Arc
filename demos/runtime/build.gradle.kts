plugins {
    id("arc.base")
    `java-library`
}

dependencies {
    api(project(":demos:controls"))
    api(projects.arcExtensions.arcLighting.arcLightingCommon)
    api(projects.arcCommon)
    api(projects.arcExtensions.arcRenderer.arcRendererCommon)
    implementation(projects.arcExtensions.arcInput.arcInputCore)
    implementation(project(":arc-vulkan"))
    implementation(project(":arc-opengl"))
    implementation(project(":arc-opengles"))
    runtimeOnly(project(":arc-glfw"))
    runtimeOnly(project(":arc-sdl"))
}
