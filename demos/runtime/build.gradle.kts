plugins {
    id("arc.base")
    `java-library`
}

dependencies {
    api(projects.arcCommon)
    api(projects.arcExtensions.arcRenderer.arcRendererCommon)
    implementation(project(":arc-vulkan"))
    implementation(project(":arc-opengl"))
    implementation(project(":arc-opengles"))
    runtimeOnly(project(":arc-glfw"))
    runtimeOnly(project(":arc-sdl"))
}
