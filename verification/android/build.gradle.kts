plugins {
    id("arc.android-app")
}

val ndk = providers.gradleProperty("arc.ndk").orElse(providers.environmentVariable("ANDROID_NDK_HOME"))
    .getOrElse(rootProject.layout.buildDirectory.dir("android-ndk-r30").get().asFile.absolutePath)
val vulkan = providers.gradleProperty("arc.android.vulkan").getOrElse("true").toBooleanStrict()
val host = when {
    System.getProperty("os.name").startsWith("Windows") -> "windows-x86_64"
    System.getProperty("os.name").startsWith("Mac") -> "darwin-x86_64"
    else -> "linux-x86_64"
}
val exe = if (host.startsWith("windows")) ".exe" else ""
val binaries = layout.buildDirectory.dir("generated/arc/jni")
val assets = layout.buildDirectory.dir("generated/arc/assets")
val integration = layout.projectDirectory.dir("../integration")

android {
    namespace = "arc.samples.android"

    defaultConfig {
        applicationId = namespace
        versionCode = 1
        versionName = "1.0"
    }

    sourceSets["main"].assets.directories.add(integration.dir("commonMain/resources").asFile.absolutePath)
    if (vulkan) {
        sourceSets["main"].assets.directories.add(assets.get().asFile.absolutePath)
        sourceSets["main"].jniLibs.directories.add(binaries.get().asFile.absolutePath)
    }

    buildTypes {
        release {
            if (providers.gradleProperty("arc.android.testSigning").orNull == "true") {
                signingConfig = signingConfigs["debug"]
            }
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    implementation(projects.arcSamples)
}

if (vulkan) {
    val compile = tasks.register("compileAndroidVulkan") {
        group = "build"
        description = "Compile the Android Vulkan bridge for ARM64 and x86-64 and package SPIR-V"
    }
    val clang = file("$ndk/toolchains/llvm/prebuilt/$host/bin/clang++$exe")
    val glslc = file("$ndk/shader-tools/$host/glslc$exe")
    val source = rootProject.file("backend/render/arc-vulkan/androidMain/cpp/surface.cpp")
    for ((abi, target) in mapOf("arm64-v8a" to "aarch64", "x86_64" to "x86_64")) {
        val output = binaries.get().file("$abi/libarc-vulkan.so").asFile
        val task = tasks.register<Exec>("compileVulkan$target") {
            inputs.files(source, clang)
            outputs.file(output)
            doFirst { output.parentFile.mkdirs() }
            commandLine(
                clang, "--target=$target-linux-android24", "-std=c++20", "-O2", "-fPIC", "-shared", "-static-libstdc++",
                "-Wall", "-Wextra", "-Wno-missing-field-initializers", "-Wl,--no-undefined", "-Wl,-z,max-page-size=16384",
                source, "-landroid", "-lvulkan", "-o", output
            )
        }
        compile.configure { dependsOn(task) }
    }
    for (stage in listOf("vert", "frag")) {
        val input = integration.file("androidMain/shaders/portable.$stage").asFile
        val output = assets.get().file("arc/portable.$stage.spv").asFile
        val task = tasks.register<Exec>("compileVulkan$stage") {
            inputs.files(input, glslc)
            outputs.file(output)
            doFirst { output.parentFile.mkdirs() }
            commandLine(glslc, "--target-env=vulkan1.0", "-O", input, "-o", output)
        }
        compile.configure { dependsOn(task) }
    }
    tasks.named("preBuild") { dependsOn(compile) }
}
