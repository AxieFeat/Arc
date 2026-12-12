plugins {
    `kotlin-dsl`
    `java-gradle-plugin`
}

dependencies {
    implementation(libs.plugin.kotlin)
    implementation(libs.plugin.ksp)
    implementation(libs.plugin.detekt)
    implementation(libs.plugin.multiplatform)
}

kotlin {
    jvmToolchain(
        rootProject.findProperty("jvmVersion").toString().toIntOrNull()
            ?: throw IllegalStateException("JVM version not specified")
    )
}
