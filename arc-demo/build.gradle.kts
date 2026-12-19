// Keep the original terrain entry points working for existing launch configurations.
for (task in listOf("runDemo", "compileKotlin", "build", "check", "clean", "jar", "assemble")) {
    val egl = providers.gradleProperty("arc.window").orNull == "egl"
    val scene = if (egl && task == "runDemo") "triangle" else "terrain"
    tasks.register(task) { dependsOn(":demos:$scene:$task") }
}

tasks.register("compileArcShaders") { dependsOn(":demos:voxel-runtime:compileArcShaders") }
