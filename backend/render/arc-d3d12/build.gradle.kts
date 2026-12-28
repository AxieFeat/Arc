plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.detekt")
}

kotlin {
    sourceSets {
        desktopMain.get().resources.srcDir(layout.buildDirectory.dir("generated/native"))
        desktopMain.dependencies {
            api(projects.arcD3dCommon)
        }
        desktopTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
            implementation(projects.arcGlfw)
            implementation(libs.lwjgl.glfw)
        }
    }
}

apply(from = "../d3d.gradle.kts")
apply(from = "../d3d-tests.gradle.kts")

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.register<JavaExec>("verifyPanamaHardware") {
    group = "verification"
    description = "Run the opt-in hidden Windows x64 D3D12 owner and reopen witness"
    val desktop = kotlin.targets.getByName("desktop")
    val tests = desktop.compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.compilations.getByName("main").output.allOutputs, checkNotNull(tests.runtimeDependencyFiles))
    mainClass.set("arc.d3d12.D3d12HardwareCheckKt")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    val enabled = providers.gradleProperty("arc.d3d12.hardwareTest").getOrElse("false")
    systemProperty("arc.d3d12.hardwareTest", enabled)
    doFirst {
        check(enabled == "true") { "Use -Parc.d3d12.hardwareTest=true to opt in to the real GPU witness" }
        val os = System.getProperty("os.name")
        val arch = System.getProperty("os.arch")
        check(os.startsWith("Windows") && arch in setOf("amd64", "x86_64")) { "D3D12 hardware witness requires Windows x64" }
    }
}
