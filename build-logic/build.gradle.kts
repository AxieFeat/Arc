// Convention plugins run inside Gradle. Let kotlin-dsl target the daemon JVM, including JDK 21 for Detekt.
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
