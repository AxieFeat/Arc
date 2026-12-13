plugins {
    id("arc.multiplatform")
    id("arc.detekt")
}

kotlin {
    wasmBrowser()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.arcCommon)
            implementation(projects.arcExtensions.arcInput.arcInputCommon)
        }
        desktopMain.dependencies {
            implementation(projects.arcGlfw)
            implementation(projects.arcOpengl)
            implementation(projects.arcVulkan)
            implementation(libs.kotlinx.coroutines)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutinesTest)
        }
        desktopTest.dependencies {
            implementation(projects.arcExtensions.arcInput.arcInputGlfw)
            implementation(libs.lwjgl.glfw)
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

val inputRuntime = checkNotNull(desktop.runtimeDependencyFiles).forHost()

// S01-S04 must still run without input extensions.
val runtime = inputRuntime.filter {
    !it.name.startsWith("arc-input-core-desktop-") && !it.name.startsWith("arc-input-common-desktop-")
}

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

val checkDriverIsolation = tasks.register<JavaExec>("checkDriverIsolation") {
    group = "verification"
    description = "Select graphics drivers without GLFW on the runtime classpath"

    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.output.allOutputs, runtime.filter {
        !it.name.startsWith("arc-glfw-") && !it.name.startsWith("lwjgl-glfw-")
    })
    mainClass.set("arc.samples.DriverIsolationKt")
}

tasks.named("check") {
    dependsOn(checkSampleDependencies, checkDriverIsolation)
}

fun JavaExec.configureSample(backend: String) {
    dependsOn(checkSampleDependencies)
    doFirst {
        checkNotNull(natives) { "Unsupported desktop platform $os $arch" }
    }

    val sample = providers.gradleProperty("arc.sample").getOrElse("S01")
    classpath(desktop.output.allOutputs, if (sample == "S05") inputRuntime else runtime)
    mainClass.set("arc.samples.MainKt")

    if (os.startsWith("Mac")) jvmArgs("-XstartOnFirstThread")

    systemProperty("arc.sample", sample)
    systemProperty("arc.sample.seed", providers.gradleProperty("arc.sample.seed").getOrElse("0"))
    systemProperty("arc.sample.output", layout.buildDirectory.dir("reports/samples").get().asFile)
    systemProperty("arc.window", providers.gradleProperty("arc.window").getOrElse("glfw"))
    systemProperty("arc.application", backend)
    systemProperty("arc.vulkan.validation", providers.gradleProperty("arc.vulkan.validation").getOrElse("false"))
}

tasks.register<JavaExec>("runDesktop") {
    group = "application"
    description = "Render and verify one Arc sample on the selected backend"
    configureSample(providers.gradleProperty("arc.application").getOrElse("opengl"))
    systemProperty("arc.sample.interactive", providers.gradleProperty("arc.sample.interactive").getOrElse("false"))
}

// Keep optional Vulkan detection independent of the OpenGL baseline.
val verifyOpenGL = tasks.register<JavaExec>("verifyOpenGL") {
    group = "verification"
    configureSample("opengl")
}

val verifyGlfwInput = tasks.register<JavaExec>("verifyGlfwInput") {
    group = "verification"
    description = "Exercise the installed GLFW input callbacks on both window adapters"

    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.output.allOutputs, inputRuntime)
    mainClass.set("arc.samples.GlfwInputCheckKt")
    if (os.startsWith("Mac")) jvmArgs("-XstartOnFirstThread")
}

tasks.register<JavaExec>("verifyDesktop") {
    group = "verification"
    description = "Verify the OpenGL baseline and Vulkan when available"
    dependsOn(verifyOpenGL, "desktopTest")
    if (providers.gradleProperty("arc.sample").orNull == "S05") dependsOn(verifyGlfwInput)
    configureSample("vulkan")
    systemProperty("arc.sample.optional", true)
    systemProperty("arc.vulkan.test", providers.gradleProperty("arc.vulkan.test").getOrElse("true"))
}
