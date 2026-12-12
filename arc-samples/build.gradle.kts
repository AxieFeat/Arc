plugins {
    id("arc.multiplatform")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        desktopMain.dependencies {
            implementation(projects.arcOpengl)
            implementation(projects.arcVulkan)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        desktopTest.dependencies {
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

val desktop = kotlin.targets.getByName("desktop").compilations.getByName("main")
val os = providers.systemProperty("os.name").get()
val arch = providers.systemProperty("os.arch").get()
val x64 = arch == "amd64" || arch == "x86_64"
val natives = when {
    os.startsWith("Windows") && x64 -> LwjglPlatform.WINDOWS
    os.startsWith("Linux") && x64 -> LwjglPlatform.LINUX
    os.startsWith("Mac") && x64 -> LwjglPlatform.MACOS
    os.startsWith("Mac") && (arch == "aarch64" || arch == "arm64") -> LwjglPlatform.MACOS_ARM64
    else -> null
}

// The engine modules publish LWJGL natives for several platforms.
fun FileCollection.forHost() = filter {
    "-natives-" !in it.name || it.name.endsWith("-${natives?.classifier}.jar")
}

val runtime = checkNotNull(desktop.runtimeDependencyFiles).forHost()

tasks.withType<Test>().configureEach {
    classpath = classpath.forHost()
    useJUnitPlatform()
}

val checkSampleDependencies = tasks.register("checkSampleDependencies") {
    group = "verification"
    description = "Check the desktop sample runtime and write its dependency list"

    val report = layout.buildDirectory.file("reports/samples/dependencies.txt")
    inputs.files(runtime)
    outputs.file(report)

    doLast {
        val names = runtime.files.map { it.name }.sorted()
        val file = report.get().asFile
        file.parentFile.mkdirs()
        file.writeText(names.joinToString("\n", postfix = "\n"))

        val allowed = listOf("annotations", "core", "common", "glfw", "opengl", "vulkan")
        val forbidden = names.filter { name ->
            name.startsWith("lwjgl-openal-") || (name.startsWith("arc-") && allowed.none { name.startsWith("arc-$it-desktop-") })
        }
        check(forbidden.isEmpty()) { "Unexpected sample dependencies: $forbidden" }
    }
}

tasks.named("check") {
    dependsOn(checkSampleDependencies)
}

fun JavaExec.configureSample(backend: String) {
    dependsOn(checkSampleDependencies)
    doFirst {
        checkNotNull(natives) { "Unsupported desktop platform $os $arch" }
    }

    classpath(desktop.output.allOutputs, runtime)
    mainClass.set("arc.samples.MainKt")

    if (os.startsWith("Mac")) jvmArgs("-XstartOnFirstThread")

    systemProperty("arc.sample", providers.gradleProperty("arc.sample").getOrElse("S01"))
    systemProperty("arc.sample.seed", providers.gradleProperty("arc.sample.seed").getOrElse("0"))
    systemProperty("arc.sample.output", layout.buildDirectory.dir("reports/samples").get().asFile)
    systemProperty("arc.application", backend)
    systemProperty("arc.vulkan.validation", providers.gradleProperty("arc.vulkan.validation").getOrElse("false"))
}

tasks.register<JavaExec>("runDesktop") {
    group = "application"
    description = "Render and verify one Arc sample on the selected backend"
    configureSample(providers.gradleProperty("arc.application").getOrElse("opengl"))
}

// Each backend installs its own factories in ArcObjectProvider, so use separate JVMs.
val verifyOpenGL = tasks.register<JavaExec>("verifyOpenGL") {
    group = "verification"
    configureSample("opengl")
}

tasks.register<JavaExec>("verifyDesktop") {
    group = "verification"
    description = "Verify the OpenGL baseline and Vulkan when available"
    dependsOn(verifyOpenGL, "desktopTest")
    configureSample("vulkan")
    systemProperty("arc.sample.optional", true)
    systemProperty("arc.vulkan.test", providers.gradleProperty("arc.vulkan.test").getOrElse("true"))
}
