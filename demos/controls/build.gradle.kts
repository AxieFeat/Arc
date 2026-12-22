plugins {
    id("arc.base")
    `java-library`
}

dependencies {
    api(projects.arcCommon)
    implementation(projects.arcExtensions.arcRenderer.arcRendererCommon)
    implementation("pixzel.engine:pixzel-arc:0.1.0-dev")
    implementation("pixzel.engine:pixzel-common:0.1.0-dev")
    implementation(projects.arcExtensions.arcFont.arcFontNative)
    implementation(projects.arcExtensions.arcInput.arcInputCore)
}
