plugins {
    id("arc.base")
}

dependencies {
    implementation(project(":demos:runtime"))
    implementation(projects.arcExtensions.arcLighting.arcLightingCommon)
}
