plugins {
    id("arc.kotlin")
}

dependencies {
    implementation(projects.arcAnnotations)
    implementation(libs.ksp)
    implementation(libs.annotations)
}
