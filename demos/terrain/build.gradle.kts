plugins {
    id("arc.base")
}

val graphics = providers.gradleProperty("arc.application").getOrElse("opengl")
val defaultWindow = if (graphics == "opengles") "sdl" else "glfw"
val window = providers.gradleProperty("arc.window").getOrElse(defaultWindow)

if (window == "sdl" || window == "auto" && defaultWindow == "sdl") {
    configurations.named("runtimeClasspath") {
        exclude(module = "arc-glfw")
        exclude(module = "lwjgl-glfw")
        exclude(module = "arc-egl")
    }
}

dependencies {
    implementation(libs.gson)
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
    implementation(project(":demos:voxel-runtime"))
    implementation(projects.arcExtra)
    implementation(projects.arcExtensions.arcInput.arcInputCommon)
    implementation(projects.arcExtensions.arcModel.arcModelSimple)
    implementation(projects.arcExtensions.arcLighting.arcLightingCommon)
    implementation(projects.arcExtensions.arcFont.arcFontSimple)
    implementation("de.articdive:jnoise-pipeline:4.1.0")
    implementation(libs.fastutil)
}

tasks.test { useJUnitPlatform() }

tasks.register<JavaExec>("runDemo") {
    group = "application"
    description = "Run Arc with the selected rendering backend"

    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("arc.demo.LaunchTerrainKt")
    if (System.getProperty("os.name").startsWith("Mac")) jvmArgs("-XstartOnFirstThread")

    systemProperty("arc.window", window)
    systemProperty("arc.application", graphics)
    if (graphics == "opengles") {
        systemProperty("org.lwjgl.librarypath", rootProject.file("natives").absolutePath)
        systemProperty("java.library.path", rootProject.file("natives").absolutePath)
    }
    systemProperty("arc.vulkan.validation", providers.gradleProperty("arc.vulkan.validation").getOrElse("false"))
    systemProperty("arc.demo.boundary", providers.gradleProperty("arc.demo.boundary").getOrElse("false"))
    systemProperty("arc.demo.profileGeneration", providers.gradleProperty("arc.demo.profileGeneration").getOrElse("false"))
    providers.gradleProperty("arc.demo.frames").orNull?.let { systemProperty("arc.demo.frames", it) }
}

tasks.register<JavaExec>("benchmarkBoundaries") {
    group = "verification"
    description = "Measure CPU column-boundary occupancy scans"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("arc.demo.world.chunk.BoundaryMaskBenchmarkKt")
    jvmArgs("-Xms96m", "-Xmx96m", "-XX:ActiveProcessorCount=2")
}
