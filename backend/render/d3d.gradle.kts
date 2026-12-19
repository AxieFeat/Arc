val arch = providers.systemProperty("os.arch").get()
val windows = providers.systemProperty("os.name").get().startsWith("Windows")
val driver = project.name.removePrefix("arc-")
val native = rootProject.file("arc-native/src/main/cpp/d3d")
val shared = rootProject.file("backend/render/arc-d3d-common/src/main/cpp")
val sources = file("src/main/cpp")
val output = layout.buildDirectory.dir("generated/native/windows-x64")

if (windows && arch in setOf("amd64", "x86_64")) {
    val compileBridge = tasks.register<Exec>("compileBridge") {
        val headers = file(providers.systemProperty("java.home").get()).resolve("include")
        val compiler = providers.gradleProperty("arc.d3d.compiler").getOrElse("g++")
        val dll = output.get().file("arc-$driver.dll").asFile

        inputs.files(native, shared, sources)
        inputs.property("compiler", compiler)
        outputs.file(dll)
        doFirst { dll.parentFile.mkdirs() }
        commandLine(
            compiler, "-std=c++20", "-O2", "-shared", "-static", "-Wall", "-Wextra",
            "-I$headers", "-I$headers/win32", "-I$native", "-I$shared", "$sources/$driver.cpp",
            "-l$driver", "-ldxgi", "-ldxguid", "-ld3dcompiler", "-lole32", "-luuid", "-o", dll
        )
    }

    tasks.named("desktopProcessResources") { dependsOn(compileBridge) }
}
