// Host-only C++ fixtures. Never include these executables in the generated driver resources.
val windows = providers.systemProperty("os.name").get().startsWith("Windows", ignoreCase = true)
val compiler = providers.gradleProperty("arc.nativeTests.compiler")
    .orElse(providers.gradleProperty("arc.d3d.compiler"))
    .orElse(providers.environmentVariable("CXX"))
    .orElse(if (windows) "g++" else "c++")
val compilerVersion = providers.exec {
    commandLine(compiler.get(), "--version")
}.standardOutput.asText
val sharedHeaders = project.relativePath(rootProject.file("backend/render/arc-d3d-common/src/main/cpp"))
val options = listOf("-std=c++20", "-O2", "-Wall", "-Wextra", "-Werror", "-UNDEBUG", "-I$sharedHeaders") +
        if (windows) listOf("-static") else emptyList()

val fixtures = layout.projectDirectory.dir("src/test/cpp")
val sources = fixtures.asFileTree.matching { include("**/*Test.cpp") }.files.sortedBy { it.invariantSeparatorsPath }
val headers = files(
    fileTree("src") { include("**/*.hpp", "**/*.h") },
    rootProject.fileTree("backend/render/arc-d3d-common/src/main/cpp") { include("**/*.hpp", "**/*.h") },
    rootProject.fileTree("arc-native/src/main/cpp/d3d") { include("**/*.hpp", "**/*.h") },
)

val runs = sources.map { source ->
    val relative = source.relativeTo(fixtures.asFile).invariantSeparatorsPath.removeSuffix(".cpp")
    val name = relative.split('/').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
    val suffix = if (windows) ".exe" else ""
    val binary = layout.buildDirectory.file("native-tests/$relative$suffix")
    val compile = tasks.register<Exec>("compileNative$name") {
        inputs.file(source).withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.files(headers).withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.property("compiler", compiler)
        inputs.property("compilerVersion", compilerVersion)
        inputs.property("options", options)
        inputs.property("os", providers.systemProperty("os.name"))
        inputs.property("arch", providers.systemProperty("os.arch"))
        outputs.file(binary)

        val executable = binary.get().asFile
        doFirst { executable.parentFile.mkdirs() }
        commandLine(listOf(compiler.get()) + options + listOf(source.absolutePath, "-o", executable.absolutePath))
    }
    tasks.register<Exec>("runNative$name") {
        dependsOn(compile)
        inputs.file(binary).withPathSensitivity(PathSensitivity.RELATIVE)
        commandLine(binary.get().asFile.absolutePath)
    }
}

tasks.register("checkNative") {
    group = "verification"
    description = "Compile and run the portable C++20 fixtures in this Direct3D module"
    dependsOn(runs)
    if (runs.isEmpty()) {
        val path = fixtures.asFile
        doLast { throw GradleException("No *Test.cpp native fixtures found in $path") }
    }
}
