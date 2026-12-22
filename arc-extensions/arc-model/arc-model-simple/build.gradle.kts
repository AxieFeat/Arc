plugins {
    id("arc.multiplatform")
    id("arc.publishing")
    id("arc.ksp")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.arcExtensions.arcModel.arcModelCore)
        }
        desktopTest.dependencies {
            implementation(projects.arcCommon)
            implementation(projects.arcExtensions.arcRenderer.arcRendererCommon)
            implementation(kotlin("test"))
            implementation("org.junit.jupiter:junit-jupiter:5.13.4")
            runtimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
        }
    }
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

tasks.register<JavaExec>("benchmarkAnimationSampling") {
    group = "verification"
    description = "Compare compiled animation sampling with a sorted linear reference on one JVM thread"
    val target = kotlin.targets.getByName("desktop")
    val tests = target.compilations.getByName("test")
    classpath(tests.output.allOutputs, target.compilations.getByName("main").output.allOutputs, configurations.named("desktopTestRuntimeClasspath"))
    mainClass.set("arc.model.AnimationSamplingBenchmarkKt")
    jvmArgs("-Xms96m", "-Xmx96m", "-XX:ActiveProcessorCount=2")
}
