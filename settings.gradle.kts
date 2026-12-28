@file:Suppress("UnstableApiUsage")

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "arc"
includeBuild("arc-native")

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.PREFER_SETTINGS

    repositories {
        mavenLocal() {
            content {
                includeVersionByRegex("arc[.]engine", "arc-.*", "1[.]0-layout-SNAPSHOT")
            }
        }
        google()
        mavenCentral()
        maven("https://repo.arial.su/releases")
        maven("https://repo.arial.su/snapshots")

        // PREFER_SETTINGS ignores the distribution repositories added by the Kotlin/Wasm plugin.
        ivy("https://github.com/WebAssembly/binaryen/releases/download") {
            content { includeModule("com.github.webassembly", "binaryen") }
            patternLayout { artifact("version_[revision]/[artifact]-version_[revision]-[classifier].[ext]") }
            metadataSources { artifact() }
        }
        ivy("https://nodejs.org/dist") {
            content { includeModule("org.nodejs", "node") }
            patternLayout { artifact("v[revision]/[artifact]-v[revision]-[classifier].[ext]") }
            metadataSources { artifact() }
        }
        ivy("https://github.com/yarnpkg/yarn/releases/download") {
            content { includeModule("com.yarnpkg", "yarn") }
            patternLayout { artifact("v[revision]/[artifact]-v[revision].[ext]") }
            metadataSources { artifact() }
        }
    }
}

pluginManagement {
    includeBuild("build-logic")

    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

// Keep the target graph and the platform-specific projects in sync.
val localDesktop = providers.gradleProperty("arc.localDesktop").orNull == "true" ||
    providers.gradleProperty("publishingVersion").orNull == "1.0-layout-SNAPSHOT"
require(!localDesktop || providers.gradleProperty("publishRemote").orNull != "true") {
    "The desktop profile is for local publication only."
}
gradle.extra["arc.localDesktopProfile"] = localDesktop

// Main modules
project("annotations")
project("annotation-processor")
project("core")
project("common")

// Render backends
render("opengl")
render("opengles")
render("vulkan")
render("d3d-common")
render("d3d11")
render("d3d12")
if (!localDesktop) {
    render("metal")
}
render("webgl")
render("webgpu")

// Window backends
window("glfw")
window("egl-common")
window("egl")
window("sdl")
if (!localDesktop) {
    window("android")
}
window("canvas")

project("extensions")
extension("font", "core", "simple", "native")
extension("model", "core", "simple")
extension("display", "core", "common", "opengl")
extension("audio", "core", "openal")
extension("profiler", "core", "simple")
extension("input", "core", "common", "glfw", "sdl")

extension("renderer", "core", "common")
extension("lighting", "core", "common")
extension("postprocessing")
extension("raytracing", "core", "common", "vulkan", "d3d12")

// A scene owns its assets and runs with a single renderer and window selection.
include(":demos")
include(":demos:controls")
include(":demos:runtime")
include(":demos:voxel-runtime")
include(":demos:ray-runtime")
include(":demos:triangle")
include(":demos:cube")
include(":demos:terrain")
include(":demos:lighting")
include(":demos:instancing")
include(":demos:raytracing")
include(":demos:path-tracing")
include(":demos:compute")
include(":demos:shadows")
include(":demos:render-graph")
include(":demos:sound")
include(":demos:input")

if (!localDesktop) {
    // Keep existing task paths and type-safe accessors independent of the verification layout.
    project("samples")
    settings.project(":arc-samples").projectDir = file("verification/integration")
    include(":arc-android-sample")
    settings.project(":arc-android-sample").projectDir = file("verification/android")
}

/**
 * Function for including main subprojects.
 *
 * @param moduleName Name of subproject without project prefix.
 *
 * @return The final name of the subproject includes the project prefix.
 */
fun project(moduleName: String): String {
    return "${rootProject.name}-$moduleName".also { name -> include(name) }
}

/**
 * Function for including rendering backends subprojects.
 */
fun render(moduleName: String) {
    val module = project(moduleName)

    // We use `settings.project()` because has own `project` function.
    settings.project(":$module").projectDir = file("backend/render/$module")
}

/**
 * Function for including window backends subprojects.
 */
fun window(moduleName: String) {
    val module = project(moduleName)

    // We use `settings.project()` because has own `project` function.
    settings.project(":$module").projectDir = file("backend/window/$module")
}

fun extension(name: String, vararg impl: String) {
    val extension = "${rootProject.name}-extensions:${rootProject.name}-$name"
    include(extension)

    impl.forEach {
        include("$extension:${rootProject.name}-$name-$it")
    }
}
