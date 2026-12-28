val os = providers.systemProperty("os.name").get()
val windows = os.startsWith("Windows")
val mac = os.startsWith("Mac")
val linux = os.startsWith("Linux")

val compiler = providers.gradleProperty("arc.nativeTests.compiler")
    .orElse(providers.gradleProperty("arc.d3d.compiler"))
    .orElse(providers.environmentVariable("CXX"))
    .orElse(if (windows) "g++" else "c++")
val compilerVersion = providers.exec {
    commandLine(compiler.get(), "--version")
}.standardOutput.asText

val nativeRoot = rootProject.file("arc-native/src/main")
val header = nativeRoot.resolve("headers/ArcEglBridge.h")
val options = listOf("-std=c++17", "-O2", "-Wall", "-Wextra", "-Werror", "-I${header.parentFile.absolutePath}") +
        when {
            windows -> listOf("-shared", "-static")
            mac -> listOf("-dynamiclib")
            else -> listOf("-shared", "-fPIC")
        }

val stub = layout.buildDirectory.file("native-tests/${System.mapLibraryName("ArcEGLBridgeStub")}")
val incompatible = layout.buildDirectory.file("native-tests/${System.mapLibraryName("ArcEGLBridgeIncompatible")}")

fun compileFixture(name: String, source: File, output: Provider<RegularFile>) = tasks.register<Exec>(name) {
    inputs.files(source, header).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("compiler", compiler)
    inputs.property("compilerVersion", compilerVersion)
    inputs.property("options", options)
    inputs.property("host", os)
    inputs.property("arch", providers.systemProperty("os.arch"))
    outputs.file(output)

    val binary = output.get().asFile
    doFirst {
        check(windows || mac || linux) { "Unsupported host for EGL bridge C ABI tests: $os" }
        binary.parentFile.mkdirs()
    }
    commandLine(listOf(compiler.get()) + options + listOf(source.absolutePath, "-o", binary.absolutePath))
}

val compileStub = compileFixture("compileEglBridgeStub", nativeRoot.resolve("cpp/StubEGLBridge.cpp"), stub)
val compileIncompatible = compileFixture(
    "compileIncompatibleEglBridgeStub",
    file("desktopTest/cpp/MissingEglSymbol.cpp"),
    incompatible
)

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    dependsOn(compileStub, compileIncompatible)
    inputs.files(stub, incompatible)
    systemProperty("arc.egl.test.stub", stub.get().asFile.absolutePath)
    systemProperty("arc.egl.test.incompatible", incompatible.get().asFile.absolutePath)
    jvmArgs("--enable-native-access=ALL-UNNAMED", "--illegal-native-access=deny")
}
