plugins {
    id("arc.base")
}

dependencies {
    implementation(projects.arcAnnotations)
    implementation(libs.ksp)
    implementation(libs.annotations)

    testImplementation(libs.kspAnalysis)
    testImplementation(libs.kspConfig)
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
}

tasks.test {
    useJUnitPlatform()
}
