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

fun ResolvedComponentResult.requireLogbackChild(name: String): ResolvedComponentResult {
    val child = dependencies.filterIsInstance<ResolvedDependencyResult>().singleOrNull {
        val module = it.selected.moduleVersion
        !it.isConstraint && module?.group == "ch.qos.logback" && module.name == name
    }?.selected
    checkNotNull(child) { "Expected $id to request $name directly" }
    val requesters = child.dependents.filterNot { it.isConstraint }.map { it.from.id }.toSet()
    check(requesters == setOf(id)) { "Unexpected $name requesters: $requesters, expected only $id" }
    println("$name requested only by $id")

    return child
}

val main = sourceSets.main.get()

tasks.register<JavaExec>("checkNoProvider") {
    // Drop only the executable's declaration. Any transitive provider must still be visible.
    val unbound = configurations.runtimeClasspath.get().copyRecursive {
        it.group != "ch.qos.logback" || it.name != "logback-classic"
    }
    classpath(main.output, unbound)
    mainClass.set("arc.samples.LoggingProbe")
    args("nop")
}

val classpathCheck = tasks.register<JavaExec>("checkRuntime") {
    classpath = main.runtimeClasspath
    mainClass.set("arc.samples.LoggingProbe")
    val compileArtifacts = configurations.compileClasspath.get().incoming.artifacts.resolvedArtifacts
    val runtime = configurations.runtimeClasspath.get().incoming
    val artifacts = runtime.artifacts.resolvedArtifacts
    val root = runtime.resolutionResult.rootComponent
    doFirst {
        val compileModules = compileArtifacts.get().mapNotNull { it.id.componentIdentifier as? ModuleComponentIdentifier }
        check(compileModules.any { it.group == "io.github.oshai" && it.module == "kotlin-logging-jvm" })
        check(compileModules.any { it.group == "org.slf4j" && it.module == "slf4j-api" })
        check(compileModules.none { it.group == "ch.qos.logback" }) { "Logback leaked onto the consumer compile classpath" }

        val classic = root.get().requireLogbackChild("logback-classic")
        classic.requireLogbackChild("logback-core")
        val provider = artifacts.get().single { it.id.componentIdentifier == classic.id }
        args(provider.file.absolutePath)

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
