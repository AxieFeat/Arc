@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import arc.build.LwjglPlatform
import arc.build.wasmBrowser
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    id("arc.multiplatform")
    id("arc.detekt")
    id("arc.shaders")
}

apply(from = rootProject.file("backend/render/dxil.gradle.kts"))
apply(from = "release.gradle.kts")

kotlin {
    wasmBrowser()
    wasmJs {
        binaries.executable()
        browser {
            commonWebpackConfig {
                outputFileName = "arc.js"
            }
        }
    }
    targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget>().configureEach {
        binaries.framework {
            baseName = "ArcSamples"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.arcCommon)
            implementation(projects.arcExtensions.arcRenderer.arcRendererCommon)
            implementation(projects.arcExtensions.arcLighting.arcLightingCommon)
            implementation(projects.arcExtensions.arcPostprocessing)
            implementation(projects.arcExtensions.arcRaytracing.arcRaytracingCommon)
            implementation(projects.arcExtensions.arcInput.arcInputCommon)
        }
        wasmJsMain.dependencies {
            implementation(projects.arcCanvas)
            implementation(projects.arcWebgl)
            implementation(projects.arcWebgpu)
            implementation(libs.kotlinx.coroutines)
        }
        iosMain.dependencies {
            implementation(projects.arcMetal)
            implementation(libs.kotlinx.coroutines)
        }
        androidMain.dependencies {
            implementation(projects.arcAndroid)
            implementation(projects.arcOpengles)
            implementation(projects.arcVulkan)
            implementation(libs.kotlinx.coroutines)
        }
        desktopMain.get().resources.srcDir(layout.buildDirectory.dir("generated/arcShaders"))
        desktopMain.dependencies {
            implementation(projects.arcExtensions.arcProfiler.arcProfilerCore)
            runtimeOnly(projects.arcGlfw)
            runtimeOnly(libs.logback)
            implementation(projects.arcOpengl)
            compileOnly(projects.arcOpengles)
            compileOnly(projects.arcSdl)
            compileOnly(libs.lwjgl.sdl)
            implementation(projects.arcVulkan)
            implementation(projects.arcD3dCommon)
            implementation(projects.arcExtensions.arcRaytracing.arcRaytracingVulkan)
            implementation(projects.arcExtensions.arcRaytracing.arcRaytracingD3d12)
            implementation(libs.kotlinx.coroutines)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutinesTest)
        }
        // Benchmarks use the same test fixtures and driver classpaths as the desktop checks.
        desktopTest.get().kotlin.srcDir("../benchmarks/desktopTest/kotlin")
        desktopTest.dependencies {
            implementation(projects.arcGlfw)
            implementation(projects.arcExtensions.arcInput.arcInputGlfw)
            implementation(libs.lwjgl.glfw)
            implementation(projects.arcExtensions.arcInput.arcInputSdl)
            implementation(libs.lwjgl.sdl)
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

// Resolve the SDL application without the compatibility window pulled in by the graphics drivers.
val sdlClasspath = configurations.create("sdlRuntimeClasspath") {
    extendsFrom(configurations.getByName("desktopRuntimeClasspath"))
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(KotlinPlatformType.attribute, KotlinPlatformType.jvm)
    }
    exclude(module = "arc-egl")
    exclude(module = "arc-glfw")
    exclude(module = "lwjgl-glfw")
}
dependencies.add(sdlClasspath.name, projects.arcExtensions.arcInput.arcInputSdl)
dependencies.add(sdlClasspath.name, projects.arcOpengles)
val sdlRuntime = sdlClasspath.forHost()

// Resolve JNI libraries only for a sample explicitly selecting that Direct3D backend.
val directDrivers = mapOf("d3d11" to projects.arcD3d11, "d3d12" to projects.arcD3d12).mapValues { (id, driver) ->
    val files = configurations.create("${id}Runtime") {
        isCanBeConsumed = false
        isTransitive = false
        attributes {
            attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
            attribute(KotlinPlatformType.attribute, KotlinPlatformType.jvm)
        }
    }
    dependencies.add(files.name, driver)
    files
}

val sampleId = providers.gradleProperty("arc.sample").getOrElse("S01")
val defaultWindow = if (sampleId >= "S06") "sdl" else "glfw"
val windowId = providers.gradleProperty("arc.window").getOrElse(defaultWindow)
val useSdl = windowId == "sdl" || (windowId == "auto" && defaultWindow == "sdl")

// S01-S04 must still run without input extensions.
val runtime = inputRuntime.filter {
    listOf("renderer", "lighting", "postprocessing", "model", "raytracing", "d3d", "profiler").none { name -> it.name.startsWith("arc-$name") } &&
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

val checkSdlDependencies = tasks.register("checkSdlDependencies") {
    group = "verification"
    description = "Verify SDL natives and the absence of GLFW on the SDL classpath"

    val report = layout.buildDirectory.file("reports/samples/sdl-dependencies.txt")
    inputs.files(sdlRuntime)
    outputs.file(report)

    doLast {
        val names = sdlRuntime.files.map { it.name }.sorted()
        val file = report.get().asFile
        file.parentFile.mkdirs()
        file.writeText(names.joinToString("\n", postfix = "\n"))

        check(names.none { it.contains("glfw", ignoreCase = true) }) { "Unexpected GLFW dependency in SDL runtime" }
        check(names.any { it.startsWith("arc-input-sdl-desktop-") })
        check(names.any { it.startsWith("arc-sdl-desktop-") })
        check(names.count { it.startsWith("lwjgl-sdl-") && "-natives-" in it } == 1) { "Missing host SDL native library" }
    }
}

fun JavaExec.configureSample(backend: String, sample: String = sampleId, window: String = windowId) {
    val sdl = window == "sdl" || (window == "auto" && sample >= "S06")
    dependsOn(if (sdl) checkSdlDependencies else checkSampleDependencies)
    doFirst {
        checkNotNull(natives) { "Unsupported desktop platform $os $arch" }
    }

    val libraries = when {
        sdl -> sdlRuntime
        sample >= "S05" -> inputRuntime
        else -> runtime
    }
    classpath(desktop.output.allOutputs, libraries)
    directDrivers[backend]?.let { classpath(it) }
    if (backend == "d3d12") {
        dependsOn("compileDxil")
        classpath(layout.buildDirectory.dir("generated/arcDxil"))
    }
    mainClass.set("arc.samples.MainKt")

    if (os.startsWith("Mac")) {
        jvmArgs("-XstartOnFirstThread")
        if (window == "egl") jvmArgs("--enable-native-access=ALL-UNNAMED")
    }

    if (sdl && os.startsWith("Windows") && backend in setOf("opengles", "auto")) {
        systemProperty("org.lwjgl.librarypath", rootProject.file("natives").absolutePath)
        systemProperty("java.library.path", rootProject.file("natives").absolutePath)
    }

    systemProperty("arc.sample", sample)
    systemProperty("arc.sample.compatible", providers.gradleProperty("arc.sample.compatible").getOrElse("false"))
    systemProperty("arc.sample.seed", providers.gradleProperty("arc.sample.seed").getOrElse("0"))
    systemProperty("arc.sample.output", layout.buildDirectory.dir("reports/samples").get().asFile)
    systemProperty("arc.window", window)
    systemProperty("arc.application", backend)
    systemProperty("arc.d3d11.maxFeatureLevel", providers.gradleProperty("arc.d3d11.maxFeatureLevel").getOrElse("11.1"))
    // Native access is granted to the actual selected D3D11 sample JVM, not the Gradle daemon.
    if (backend == "d3d11" && providers.gradleProperty("arc.d3d11.panama").orNull == "true") {
        systemProperty("arc.d3d11.panama", true)
        jvmArgs("--enable-native-access=ALL-UNNAMED")
    }
    systemProperty("arc.d3d12.gpuValidation", providers.gradleProperty("arc.d3d12.gpuValidation").getOrElse("false"))
    systemProperty("arc.d3d.debug", providers.gradleProperty("arc.d3d.debug").getOrElse("false"))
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

val verifySdl = tasks.register<JavaExec>("verifySdl") {
    group = "verification"
    description = "Exercise SDL3 events, GL context rollback and window services without GLFW"
    dependsOn(checkSdlDependencies, ":arc-sdl:desktopTest")

    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.output.allOutputs, sdlRuntime)
    mainClass.set("arc.samples.SdlCheckKt")
    if (os.startsWith("Mac")) jvmArgs("-XstartOnFirstThread")
}

val verifyOpenGLES = tasks.register<JavaExec>("verifyOpenGLES") {
    group = "verification"
    configureSample("opengles")
}

tasks.register<JavaExec>("verifyDesktop") {
    group = "verification"
    description = "Verify the selected desktop window and its supported graphics backends"
    if (useSdl) {
        dependsOn(verifySdl, "desktopTest")
        if (sampleId < "S07") {
            configureSample("opengl")
            return@register
        }
        dependsOn(verifyOpenGLES)
    }

    dependsOn(verifyOpenGL, "desktopTest")
    if (providers.gradleProperty("arc.sample").orNull == "S05") dependsOn(verifyGlfwInput)
    configureSample("vulkan")
    systemProperty("arc.sample.optional", true)
    systemProperty("arc.vulkan.test", providers.gradleProperty("arc.vulkan.test").getOrElse("true"))
}

// Run every scenario in a fresh JVM. No graphics or window state survives between drivers.
val geometryChecks = listOf("S07", "S08", "S09", "S10").flatMap { sample ->
    listOf("opengl", "opengles", "vulkan").map { backend ->
        tasks.register<JavaExec>("verify$sample${backend.replaceFirstChar { it.uppercase() }}") {
            configureSample(backend, sample, "sdl")
            systemProperty("arc.sample.compatible", false)
        }
    }
}

val compatibilityChecks = listOf("S09", "S10").map { sample ->
    tasks.register<JavaExec>("verify${sample}Compatible") {
        configureSample("opengl", sample, "sdl")
        systemProperty("arc.sample.compatible", true)
    }
}

val verifySdlAuto = tasks.register<JavaExec>("verifySdlAuto") {
    configureSample("auto", "S07", "auto")
}

tasks.register("verifyGeometry") {
    group = "verification"
    description = "Run S07-S10 on GL, GLES and Vulkan with the SDL host, including AUTO and compatibility profiles"
    dependsOn("desktopTest", verifySdl, verifySdlAuto, geometryChecks, compatibilityChecks)
}

val renderingChecks = (11..20).flatMap { number ->
    val sample = "S$number"
    listOf("opengl", "opengles", "vulkan").map { backend ->
        tasks.register<JavaExec>("verify$sample${backend.replaceFirstChar { it.uppercase() }}") {
            configureSample(backend, sample, "sdl")
        }
    }
}

val renderingCompatibility = listOf("S14", "S19").map { sample ->
    tasks.register<JavaExec>("verify${sample}Compatible") {
        configureSample("opengl", sample, "sdl")
        systemProperty("arc.sample.compatible", true)
    }
}

tasks.register("verifyRendering") {
    group = "verification"
    description = "Run S11-S20 on GL, GLES and Vulkan with the SDL host"
    dependsOn("desktopTest", verifySdl, renderingChecks, renderingCompatibility)
}

tasks.register<JavaExec>("benchmarkS24") {
    configureSample("vulkan", "S24", "sdl")
    systemProperty("arc.sample.benchmark", true)
}

tasks.register<JavaExec>("verifyS42") {
    configureSample("vulkan", "S42", "sdl")
}

tasks.register<JavaExec>("benchmarkS42") {
    configureSample("vulkan", "S42", "sdl")
    systemProperty("arc.sample.benchmark", true)
}

tasks.register<JavaExec>("benchmarkS41") {
    configureSample("vulkan", "S41", "sdl")
    systemProperty("arc.sample.benchmark", true)
}

tasks.register<JavaExec>("verifyS41") {
    configureSample("vulkan", "S41", "sdl")
}

tasks.register<JavaExec>("verifyS41Compatible") {
    configureSample("vulkan", "S41", "sdl")
    systemProperty("arc.sample.compatible", true)
}

val advancedChecks = (21..27).flatMap { number ->
    val sample = "S$number"
    listOf("opengl", "opengles", "vulkan").map { backend ->
        tasks.register<JavaExec>("verify$sample${backend.replaceFirstChar { it.uppercase() }}") {
            configureSample(backend, sample, "sdl")
        }
    }
}

tasks.register("verifyAdvanced") {
    group = "verification"
    description = "Compare advanced rendering scenarios across desktop drivers"
    dependsOn("desktopTest", verifySdl, advancedChecks, "verifyS25Compatible")
}

tasks.register<JavaExec>("verifyS26Budget") {
    configureSample("vulkan", "S26", "sdl")
    systemProperty("arc.sample.rayBudget", 128L * 96 * 68)
    val manifest = layout.buildDirectory.file("reports/limited-hybrid.txt").get().asFile
    systemProperty("arc.sample.manifest", manifest)
    doFirst { manifest.parentFile.mkdirs() }
    doLast {
        val report = File(manifest.readText().trim()).resolve("result.properties").readText()
        check("rasterAfterResize=true" in report && "remainingAccelerationBytes=0" in report)
    }
}

tasks.register<JavaExec>("verifyS25Compatible") {
    configureSample("vulkan", "S25", "sdl")
    systemProperty("arc.sample.compatible", true)
}

fun registerDirectCheck(label: String, forest: Boolean) {
    val reports = layout.buildDirectory.dir("reports/samples/$label")
    val runs = listOf("glfw", "sdl").flatMap { host ->
        listOf("vulkan", "d3d11", "d3d12").map { backend ->
            val manifest = reports.get().file("$host-$backend.txt").asFile
            tasks.register<JavaExec>("verify$label${host.replaceFirstChar { it.uppercase() }}${backend.replaceFirstChar { it.uppercase() }}") {
                val sample = if (forest) "S30" else if (backend == "d3d12") "S29" else "S28"
                configureSample(backend, sample, host)
                systemProperty("arc.sample.manifest", manifest)
                systemProperty("arc.sample.compatible", false)
                systemProperty("arc.d3d.debug", true)
                doFirst { manifest.parentFile.mkdirs() }
            }
        }
    }

    tasks.register<JavaExec>("verifyDirect$label") {
        group = "verification"
        description = "Compare Vulkan and Direct3D $label across both Windows hosts"
        dependsOn(runs)
        if (forest) dependsOn("verifyForestCompatible")
        val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
        classpath(tests.output.allOutputs, desktop.output.allOutputs, inputRuntime)
        mainClass.set("arc.samples.DirectCheckKt")
        args(reports.get().asFile, label.lowercase())
    }
}

registerDirectCheck("Cubes", false)
registerDirectCheck("Forest", true)

tasks.register<JavaExec>("verifyForestCompatible") {
    configureSample("d3d11", "S30", "sdl")
    systemProperty("arc.d3d.debug", true)
    val manifest = layout.buildDirectory.file("reports/samples/Forest/sdl-downlevel.txt").get().asFile
    systemProperty("arc.sample.manifest", manifest)
    systemProperty("arc.sample.compatible", false)
    systemProperty("arc.d3d11.maxFeatureLevel", "10.0")
    doFirst { manifest.parentFile.mkdirs() }
}

tasks.register("verifyDirect3D") {
    group = "verification"
    dependsOn("verifyDirectCubes", "verifyDirectForest", "verifyForestCompatible")
}

val rayReports = layout.buildDirectory.dir("reports/samples/Rays")
val rayComparisons = listOf("S31", "S32").flatMap { sample ->
    listOf("vulkan", "d3d12", "d3d11", "compatible").map { variant ->
        val manifest = rayReports.get().file("$sample-$variant.txt").asFile
        tasks.register<JavaExec>("verify$sample${variant.replaceFirstChar { it.uppercase() }}") {
            val compatible = variant == "compatible"
            configureSample(if (compatible) "d3d12" else variant, sample, "sdl")
            systemProperty("arc.sample.manifest", manifest)
            systemProperty("arc.sample.compatible", compatible && sample == "S31")
            systemProperty("arc.sample.queryOnly", compatible && sample == "S32")
            systemProperty("arc.d3d.debug", true)
            doFirst { manifest.parentFile.mkdirs() }
        }
    }
}

tasks.register<JavaExec>("verifyDxr") {
    group = "verification"
    description = "Compare DXR 1.1 and Vulkan query hits and accumulated images on a dual-capable adapter"
    dependsOn(rayComparisons)
    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.output.allOutputs, inputRuntime)
    mainClass.set("arc.samples.RayCheckKt")
    args(rayReports.get().asFile)
}

tasks.register<JavaExec>("benchmarkVertexLayout") {
    group = "verification"
    description = "Measure JVM instance-layout preparation and pipeline-key lookups without a graphics context"
    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.output.allOutputs, inputRuntime)
    mainClass.set("arc.samples.VertexLayoutAllocationBenchmarkKt")
    jvmArgs("-Xms96m", "-Xmx96m", "-XX:ActiveProcessorCount=2")
}

tasks.register<JavaExec>("benchmarkInitializedRanges") {
    group = "verification"
    description = "Measure initialized buffer range bookkeeping without uploading to a GPU"
    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.output.allOutputs, inputRuntime)
    mainClass.set("arc.samples.InitializedRangesBenchmarkKt")
    jvmArgs("-Xms96m", "-Xmx96m", "-XX:ActiveProcessorCount=2")
}

tasks.register<JavaExec>("benchmarkShadowMaps") {
    group = "verification"
    description = "Measure render-thread heap allocations for 11 OpenGL shadow maps and their fullscreen resolve"
    configureSample("opengl", "S17", "sdl")
    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs)
    mainClass.set("arc.samples.ShadowAllocationBenchmarkKt")
    jvmArgs("-Xms192m", "-Xmx192m", "-Xbatch", "-XX:ActiveProcessorCount=2")
}

tasks.register<JavaExec>("benchmarkFrustumHierarchy") {
    group = "verification"
    description = "Compare CPU binary section tests with hierarchical frustum containment"
    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.output.allOutputs, inputRuntime)
    mainClass.set("arc.samples.FrustumHierarchyBenchmarkKt")
    jvmArgs("-Xms96m", "-Xmx96m", "-XX:ActiveProcessorCount=2")
}

tasks.register<JavaExec>("benchmarkScreenPicking") {
    group = "verification"
    description = "Compare repeated inverse camera construction with a cached screen ray projector"
    val tests = kotlin.targets.getByName("desktop").compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.output.allOutputs, inputRuntime)
    mainClass.set("arc.samples.ScreenPickingBenchmarkKt")
    jvmArgs("-Xms96m", "-Xmx96m", "-XX:ActiveProcessorCount=2")
}
