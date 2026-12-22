import arc.build.lwjgl

plugins {
    id("arc.base")
    id("arc.shaders")
}

sourceSets.main {
    resources.srcDir(layout.buildDirectory.dir("generated/arcShaders"))
}

dependencies {
    implementation(project(":demos:controls"))
    implementation(projects.arcExtra)
    implementation(projects.arcExtensions.arcInput.arcInputSdl)
    runtimeOnly(projects.arcGlfw)
    implementation(projects.arcOpengl)
    implementation(projects.arcOpengles)
    implementation(projects.arcVulkan)

    implementation(projects.arcExtensions.arcDisplay.arcDisplayCommon)
    implementation(projects.arcExtensions.arcModel.arcModelSimple)
    implementation(projects.arcExtensions.arcFont.arcFontSimple)
    implementation(projects.arcExtensions.arcInput.arcInputCommon)

    lwjgl(libs.lwjgl.lib)
    lwjgl(libs.lwjgl.stb)
    lwjgl(libs.lwjgl.opengl)
}
