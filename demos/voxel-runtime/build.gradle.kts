import arc.build.lwjgl

plugins {
    id("arc.base")
    id("arc.shaders")
    `java-library`
}

sourceSets.main {
    resources.srcDir(layout.buildDirectory.dir("generated/arcShaders"))
}

dependencies {
    api(projects.arcCore)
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

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
}

tasks.test { useJUnitPlatform() }
