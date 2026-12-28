import arc.build.lwjglDesktop

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
    id("arc.ksp")
}

val nativeResources = layout.buildDirectory.dir("generated/native")

kotlin {
    sourceSets {
        desktopMain.get().resources.srcDir(nativeResources)
        desktopMain.dependencies {
            implementation(projects.arcEglCommon)
            implementation(libs.lwjgl.egl)
            api(projects.arcGlfw)

            lwjglDesktop(libs.lwjgl.glfw)
        }
        desktopTest.dependencies {
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

apply(from = "native-bridge.gradle.kts")
apply(from = "native-bridge-tests.gradle.kts")

val desktop = kotlin.targets.getByName("desktop")
val main = desktop.compilations.getByName("main")
val test = desktop.compilations.getByName("test")
val testClasspath = files(main.output.allOutputs, test.output.allOutputs, checkNotNull(test.runtimeDependencyFiles))

val compileStub = tasks.named<Exec>("compileEglBridgeStub")
val verifyDenied = tasks.register<JavaExec>("verifyEglNativeAccessDenied") {
    group = "verification"
    description = "Reject an FFM bridge load without native-access permission"
    dependsOn("desktopTestClasses", compileStub)
    classpath(testClasspath)
    mainClass.set("arc.window.egl.EglNativeAccessDenied")
    doFirst { systemProperty("arc.egl.test.stub", compileStub.get().outputs.files.singleFile.absolutePath) }
    jvmArgs("--illegal-native-access=deny")
}

tasks.register("verifyEglBridge") {
    group = "verification"
    description = "Verify the EGL C ABI and native-access boundary on the current host"
    dependsOn("desktopTest", verifyDenied)
}

tasks.register<JavaExec>("macEglBridgeSmoke") {
    group = "verification"
    description = "Attach a CAMetalLayer to a real hidden Cocoa GLFW window on the macOS main thread"
    dependsOn("desktopTestClasses")
    classpath(testClasspath)
    mainClass.set("arc.window.egl.MacEglBridgeSmoke")
    doFirst {
        check(System.getProperty("os.name").startsWith("Mac")) { "A macOS graphical session is required for the Cocoa window smoke test" }
    }
    jvmArgs("-XstartOnFirstThread", "--enable-native-access=ALL-UNNAMED", "--illegal-native-access=deny")
}
