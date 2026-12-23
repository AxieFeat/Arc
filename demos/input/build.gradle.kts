plugins {
    id("arc.base")
}

dependencies {
    implementation(project(":demos:runtime"))
    implementation(projects.arcExtensions.arcInput.arcInputCommon)
}
