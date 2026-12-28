/**
 * ANGLE on macOS needs a CAMetalLayer on the GLFW-owned NSWindow.
 * The bridge exposes a versioned C ABI instead of JNI.
 */

@file:Suppress("UnstableApiUsage")

plugins {
    id("cpp-library")
    id("maven-publish")
}

library {
    baseName = "ArcEGLBridge"

    targetMachines = listOf(
        machines.linux.x86_64,
        machines.windows.x86,
        machines.windows.x86_64,
        machines.macOS.x86_64,
        machines.macOS.architecture("arm64")
    )

    source.setFrom(fileTree("src/main/cpp") {
        include(if (isSystem("Mac")) "MacEGLBridge.cpp" else "StubEGLBridge.cpp")
    })
    privateHeaders.from(file("src/main/headers"))
}

tasks.withType<CppCompile>().configureEach {
    compilerArgs.addAll(toolChain.map { toolChain ->
        if (isSystem("Mac") && (toolChain is Gcc || toolChain is Clang)) {
            listOf("-x", "objective-c++", "-fvisibility=hidden")
        } else {
            emptyList()
        }
    })
}

tasks.withType<LinkSharedLibrary>().configureEach {
    linkerArgs.addAll(toolChain.map { toolChain ->
        if (toolChain is Clang && isSystem("Mac")) {
            listOf("-framework", "Cocoa", "-framework", "QuartzCore")
        } else {
            emptyList()
        }
    })
}

// A single universal library is the desktop publication payload, independent of the build host's CPU.
val macCompiler = providers.gradleProperty("arc.egl.macCompiler").orElse("clang++")
val macCompilerVersion = providers.exec {
    commandLine(macCompiler.get(), "--version")
}.standardOutput.asText
val macSdk = providers.exec {
    commandLine("xcrun", "--sdk", "macosx", "--show-sdk-path")
}.standardOutput.asText.map(String::trim)
val macSource = layout.projectDirectory.file("src/main/cpp/MacEGLBridge.cpp")
val bridgeHeader = layout.projectDirectory.file("src/main/headers/ArcEglBridge.h")
val macOutput = layout.buildDirectory.file("egl-bridge/macos-universal/libArcEGLBridge.dylib")

tasks.register<Exec>("compileMacEglBridge") {
    group = "build"
    description = "Compile the universal arm64 and x86_64 EGL bridge for macOS"
    inputs.files(macSource, bridgeHeader).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("compiler", macCompiler)
    if (isSystem("Mac")) {
        inputs.property("compilerVersion", macCompilerVersion)
        inputs.property("sdk", macSdk)
    }
    outputs.file(macOutput)

    val binary = macOutput.get().asFile
    doFirst {
        check(isSystem("Mac")) { "A macOS SDK and Clang are required to build the universal EGL bridge" }
        binary.parentFile.mkdirs()
    }
    if (isSystem("Mac")) {
        commandLine(
            macCompiler.get(), "-std=c++17", "-x", "objective-c++", "-dynamiclib", "-O2",
            "-arch", "arm64", "-arch", "x86_64", "-mmacosx-version-min=11.0", "-isysroot", macSdk.get(),
            "-fvisibility=hidden", "-Wall", "-Wextra", "-Werror",
            "-I${bridgeHeader.asFile.parentFile.absolutePath}",
            macSource.asFile.absolutePath, "-framework", "Cocoa", "-framework", "QuartzCore",
            "-Wl,-install_name,@rpath/libArcEGLBridge.dylib", "-o", binary.absolutePath
        )
    }
}

/**
 * Check the build host's operating system.
 * @param systemName Name of the operating system.
 * @return True when the current host name contains [systemName].
 */
fun isSystem(systemName: String): Boolean =
    System.getProperty("os.name").contains(systemName, ignoreCase = true)
