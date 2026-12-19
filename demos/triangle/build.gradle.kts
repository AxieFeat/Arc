plugins {
    id("arc.base")
}

dependencies {
    implementation(project(":arc-opengles"))
}

tasks.register<JavaExec>("runDemo") {
    group = "application"
    mainClass.set("arc.demo.TriangleDemoKt")
    classpath = sourceSets.main.get().runtimeClasspath
    systemProperty("org.lwjgl.librarypath", rootProject.file("natives").absolutePath)
    providers.gradleProperty("arc.demo.frames").orNull?.let { systemProperty("arc.demo.frames", it) }
}
