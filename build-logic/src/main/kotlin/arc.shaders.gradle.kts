import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

val shaderCompiler = configurations.create("shaderCompiler") {
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(KotlinPlatformType.attribute, KotlinPlatformType.jvm)
    }
}

dependencies.add(shaderCompiler.name, project(":arc-vulkan"))

val sources = layout.projectDirectory.dir("shaders")
val demoSources = rootProject.layout.projectDirectory.dir("demos/voxel-runtime/src/main/resources/arc/shader")
val packages = layout.buildDirectory.dir("generated/arcShaders")
val platform = providers.systemProperty("os.name").get()
val cpu = providers.systemProperty("os.arch").get()
val classifier = when {
    platform.startsWith("Windows") -> "windows"
    platform.startsWith("Mac") -> if (cpu == "aarch64") "macos-arm64" else "macos"
    else -> "linux"
}

tasks.register<JavaExec>("compileArcShaders") {
    group = "build"
    description = "Compile graphics stages and package portable sources and SPIR-V"
    inputs.files(sources, demoSources).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(packages)
    classpath(shaderCompiler.filter { "-natives-" !in it.name || it.name.endsWith("-natives-$classifier.jar") })
    mainClass.set("arc.vk.shader.ShaderCompilerKt")
    args(packages.get().asFile, sources.asFile, demoSources.asFile)
}

tasks.matching { it.name == "desktopProcessResources" || it.name == "processResources" }.configureEach {
    dependsOn("compileArcShaders")
}
