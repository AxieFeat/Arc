plugins {
    kotlin("jvm") version "2.4.21"
    application
}

val full = providers.gradleProperty("full").orNull == "true"
val version = providers.gradleProperty("arcVersion").get()

kotlin {
    jvmToolchain(25)
    sourceSets.main {
        kotlin.srcDir(if (full) "full" else "minimal")
    }
}

dependencies {
    implementation("arc.engine:arc-vulkan:$version")
    runtimeOnly("ch.qos.logback:logback-classic:1.6.6")
    if (full) {
        implementation("arc.engine:arc-input-common:$version")
        implementation("arc.engine:arc-renderer-common:$version")
        implementation("arc.engine:arc-lighting-common:$version")
        implementation("arc.engine:arc-postprocessing:$version")
        implementation("arc.engine:arc-raytracing-vulkan:$version")
    }
}

application {
    mainClass = "arc.samples.ConsumerKt"
}

val classpathCheck = tasks.register("checkRuntime") {
    val artifacts = configurations.runtimeClasspath.get().incoming.artifacts.resolvedArtifacts
    doLast {
        val modules = artifacts.get().mapNotNull { it.id.componentIdentifier as? ModuleComponentIdentifier }
            .filter { it.group == "arc.engine" }.map { it.module.removeSuffix("-desktop") }.toSet()
        check("arc-vulkan" in modules && "arc-glfw" in modules)
        val minimal = setOf("arc-vulkan", "arc-glfw", "arc-common", "arc-core", "arc-annotations")
        if (!full) check(modules == minimal) { "Unwanted modules: ${modules - minimal}" }
        else check("arc-renderer-common" in modules && "arc-raytracing-vulkan" in modules)
        println("Resolved Arc modules: " + modules.sorted())
    }
}

tasks.named("run") { dependsOn(classpathCheck) }
