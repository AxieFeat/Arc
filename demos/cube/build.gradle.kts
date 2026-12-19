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
    implementation(project(":demos:voxel-runtime"))
    implementation(projects.arcExtra)
    implementation(projects.arcExtensions.arcInput.arcInputCommon)
}

tasks.register<JavaExec>("runDemo") {
    group = "application"
    description = "Run Arc with the selected rendering backend"

    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("arc.demo.LaunchCubeKt")
    if (System.getProperty("os.name").startsWith("Mac")) jvmArgs("-XstartOnFirstThread")

    systemProperty("arc.window", window)
    systemProperty("arc.application", graphics)
    if (graphics == "opengles") {
        systemProperty("org.lwjgl.librarypath", rootProject.file("natives").absolutePath)
        systemProperty("java.library.path", rootProject.file("natives").absolutePath)
    }
    systemProperty("arc.vulkan.validation", providers.gradleProperty("arc.vulkan.validation").getOrElse("false"))
    providers.gradleProperty("arc.demo.frames").orNull?.let { systemProperty("arc.demo.frames", it) }
}
