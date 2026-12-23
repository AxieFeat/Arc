plugins {
    id("arc.base")
    `java-library`
}

dependencies {
    api(projects.arcCommon)
    implementation(projects.arcExtensions.arcRenderer.arcRendererCommon)
    implementation(libs.pixzel.arc)
    implementation(libs.pixzel.common)
    implementation(projects.arcExtensions.arcFont.arcFontNative)
    implementation(projects.arcExtensions.arcInput.arcInputCore)
}
