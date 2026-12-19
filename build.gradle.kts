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

    tasks.register<Sync>("stageConsumer") {
        group = "verification"
        description = "Publish local KMP metadata and desktop artifacts for the isolated consumer"
        for (path in modules) {
            dependsOn("$path:publishDesktopPublicationToConsumerRepository")
            dependsOn("$path:publishKotlinMultiplatformPublicationToConsumerRepository")
        }
        into(layout.buildDirectory.dir("consumer/application"))
        from("samples/consumer")
        from("arc-samples/commonMain/kotlin/arc/samples") {
            include("CameraScene.kt", "CameraScenario.kt", "CameraRecording.kt")
            into("full/arc/samples")
        }
        from("arc-samples/commonMain/kotlin/arc/samples") {
            include("ControlFrame.kt", "ControlScene.kt", "DrawControlFrame.kt", "SampleApplication.kt")
            into("src/main/kotlin/arc/samples")
        }
    }
}
