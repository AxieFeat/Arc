plugins {
    id("arc.base")
}

allprojects {
    group = rootProject.findProperty("group") ?: throw IllegalStateException("Project group not specified")
    version = rootProject.findProperty("version") ?: throw IllegalStateException("Project version not specified")
    description = rootProject.findProperty("description") as? String ?: run {
        logger.warn("Project description not found, fallback to empty string.")
        return@run ""
    }
}

tasks.register("checkNative") {
    group = "verification"
    description = "Run the host C++ and EGL native interoperability regression suites"
    dependsOn(":arc-d3d-common:checkNative", ":arc-d3d11:checkNative", ":arc-d3d12:checkNative", ":arc-egl:verifyEglBridge")
}

// Publish only to a disposable local repository for the independent consumer build.
if (providers.gradleProperty("arc.consumer").orNull == "true") {
    val modules = listOf(
        ":arc-annotations",
        ":arc-core",
        ":arc-common",
        ":arc-glfw",
        ":arc-vulkan",
        ":arc-extensions:arc-renderer:arc-renderer-core",
        ":arc-extensions:arc-renderer:arc-renderer-common",
        ":arc-extensions:arc-input:arc-input-core",
        ":arc-extensions:arc-input:arc-input-common",
        ":arc-extensions:arc-lighting:arc-lighting-core",
        ":arc-extensions:arc-lighting:arc-lighting-common",
        ":arc-extensions:arc-postprocessing",
        ":arc-extensions:arc-raytracing:arc-raytracing-core",
        ":arc-extensions:arc-raytracing:arc-raytracing-common",
        ":arc-extensions:arc-raytracing:arc-raytracing-vulkan",
    )
    val repository = layout.buildDirectory.dir("consumer/repository")
    modules.forEach { path ->
        project(path).pluginManager.withPlugin("maven-publish") {
            project(path).extensions.configure<PublishingExtension> {
                repositories.maven {
                    name = "Consumer"
                    url = repository.get().asFile.toURI()
                }
            }
        }
    }

    val scenes = layout.projectDirectory.dir("verification/integration/commonMain/kotlin/arc/samples")
    tasks.register<Sync>("stageConsumer") {
        group = "verification"
        description = "Publish local KMP metadata and desktop artifacts for the isolated consumer"
        for (path in modules) {
            dependsOn("$path:publishDesktopPublicationToConsumerRepository")
            dependsOn("$path:publishKotlinMultiplatformPublicationToConsumerRepository")
        }
        into(layout.buildDirectory.dir("consumer/application"))
        from("verification/consumer")
        from(scenes) {
            include("CameraScene.kt", "CameraScenario.kt", "CameraRecording.kt", "CameraFrame.kt")
            into("full/arc/samples")
        }
        from(scenes) {
            include("ControlFrame.kt", "ControlScene.kt", "drawControlFrameExtras.kt", "sampleApplicationExtras.kt")
            into("src/main/kotlin/arc/samples")
        }
    }
}

tasks.register<Exec>("auditStyle") {
    group = "verification"
    description = "Inspect Kotlin syntax and file structure across all Arc targets"
    val root = layout.projectDirectory.asFile
    val gradleHome = gradle.gradleUserHomeDir
    val sources = fileTree(root) {
        include("**/*.kt")
        if (gradleHome != root && gradleHome.toPath().startsWith(root.toPath())) {
            exclude("${gradleHome.relativeTo(root).invariantSeparatorsPath}/**")
        }
        exclude {
            // Skip generated/build-tool trees, but not a legitimate package named 'build' inside a kotlin source root.
            it.relativePath.segments.takeWhile { segment -> segment != "kotlin" }.any { segment ->
                segment.startsWith('.') || segment == "build" || segment == "out" || segment == "node_modules"
            }
        }
    }
    val compiler = checkNotNull(gradle.gradleHomeDir).resolve("lib/*")
    val tool = layout.projectDirectory.file("tools/style/ArcStyle.java")
    val output = layout.buildDirectory.file("reports/style/findings.tsv")
    val strict = providers.gradleProperty("arc.style.strict").map { it == "true" }.orElse(false)
    val version = providers.gradleProperty("javaVersion").get()
    val java = javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(version)) }

    inputs.files(sources).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(tool).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("strict", strict)
    inputs.property("gradleVersion", gradle.gradleVersion)
    outputs.file(output)
    workingDir(root)
    commandLine(java.get().executablePath.asFile, "-Dfile.encoding=UTF-8", "-cp", compiler, tool.asFile, output.get().asFile)
    if (strict.get()) args("--strict")
    doFirst {
        standardInput = sources.files.joinToString("\u0000") { it.relativeTo(root).invariantSeparatorsPath }.byteInputStream()
    }
}
