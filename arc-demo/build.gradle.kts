plugins {
    id("arc.base")
}

dependencies {
    implementation(libs.gson)
    implementation(projects.arcExtra)
    implementation(projects.arcGlfw)
    implementation(projects.arcOpengl)
    implementation(projects.arcOpengles)
    implementation(projects.arcVulkan)

    implementation(projects.arcExtensions.arcProfiler.arcProfilerSimple)
    implementation(projects.arcExtensions.arcDisplay.arcDisplayCommon)
    implementation(projects.arcExtensions.arcAudio.arcAudioOpenal)
    implementation(projects.arcExtensions.arcModel.arcModelSimple)
    implementation(projects.arcExtensions.arcFont.arcFontSimple)
    implementation(projects.arcExtensions.arcInput.arcInputCommon)

    // YOU MUSTN'T IMPLEMENT LWJGL IN REAL PROJECT, IT'S ONLY FOR TESTING FEATURES
    lwjgl(libs.lwjgl.lib)
    lwjgl(libs.lwjgl.glfw)
    lwjgl(libs.lwjgl.openal)
    lwjgl(libs.lwjgl.stb)
    lwjgl(libs.lwjgl.opengl)

    implementation("de.articdive:jnoise-pipeline:4.1.0")
    implementation(libs.fastutil)
}

tasks.register<JavaExec>("runDemo") {
    group = "application"
    description = "Run Arc with the selected rendering backend"

    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("arc.demo.MainKt")

    val graphics = providers.gradleProperty("arc.application").getOrElse("opengl")
    val window = providers.gradleProperty("arc.window").getOrElse(if (graphics == "opengles") "egl" else "glfw")
    systemProperty("arc.window", window)
    systemProperty("arc.application", graphics)
    if (window == "egl" || graphics == "opengles") {
        systemProperty("org.lwjgl.librarypath", rootProject.file("natives").absolutePath)
        systemProperty("java.library.path", rootProject.file("natives").absolutePath)
    }
    systemProperty("arc.vulkan.validation", providers.gradleProperty("arc.vulkan.validation").getOrElse("false"))
    providers.gradleProperty("arc.demo.frames").orNull?.let { systemProperty("arc.demo.frames", it) }
}
