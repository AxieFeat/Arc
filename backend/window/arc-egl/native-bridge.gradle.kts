val mac = providers.systemProperty("os.name").get().startsWith("Mac")
val nativeBuild = gradle.includedBuild("arc-native")
val relativeBinary = "macos-universal/libArcEGLBridge.dylib"
val staged = layout.buildDirectory.file("generated/native/$relativeBinary")

if (mac) {
    val source = nativeBuild.projectDir.resolve("build/egl-bridge/$relativeBinary")
    val stage = tasks.register("stageMacEglBridge") {
        group = "build"
        description = "Stage the universal EGL bridge as a desktop resource"
        dependsOn(nativeBuild.task(":compileMacEglBridge"))
        inputs.file(source).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.file(staged)

        doLast {
            check(source.isFile && source.length() > 0) { "Missing compiled universal EGL bridge" }
            source.copyTo(staged.get().asFile, overwrite = true)
        }
    }
    tasks.named("desktopProcessResources") { dependsOn(stage) }
}

val requirePackagedNative = providers.gradleProperty("arc.egl.requirePackagedNative").orNull == "true" ||
        providers.gradleProperty("publishRemote").orNull == "true"

if (mac || requirePackagedNative) {
    val verify = tasks.register("verifyPackagedEglBridge") {
        group = "verification"
        description = "Reject an incomplete desktop EGL native resource"
        if (mac) dependsOn("stageMacEglBridge")
        inputs.files(staged)
        doLast {
            val bridge = staged.get().asFile
            check(bridge.isFile && bridge.length() > 0) { "Missing universal EGL bridge; build on macOS or stage the reviewed native artifact" }
        }
    }
    tasks.named("desktopProcessResources") { dependsOn(verify) }
}
