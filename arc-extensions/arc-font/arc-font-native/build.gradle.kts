import arc.build.lwjglDesktop

plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.ksp")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.arcExtensions.arcFont.arcFontCore)
        }
        desktopMain.dependencies {
            implementation(libs.lwjgl.harfbuzz)

            lwjglDesktop(libs.lwjgl.lib)
            lwjglDesktop(libs.lwjgl.freetype)
        }
        desktopTest.dependencies {
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("arc.font.testFile", providers.gradleProperty("arc.font.testFile").getOrElse(""))
    systemProperty("arc.font.bitmapTestFile", providers.gradleProperty("arc.font.bitmapTestFile").getOrElse(""))
}

tasks.register<JavaExec>("benchmarkNativeFont") {
    group = "verification"
    description = "Measure JVM allocations while shaping multilingual text with the native font provider"
    val desktop = kotlin.targets.getByName("desktop")
    val tests = desktop.compilations.getByName("test")
    classpath(tests.output.allOutputs, desktop.compilations.getByName("main").output.allOutputs, checkNotNull(tests.runtimeDependencyFiles))
    mainClass.set("arc.font.NativeFontAllocationBenchmarkKt")
    args(providers.gradleProperty("arc.font.testFile").getOrElse(""))
    jvmArgs("-Xms96m", "-Xmx96m", "-XX:ActiveProcessorCount=2")
}
