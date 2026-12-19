import javax.imageio.ImageIO
import kotlin.math.abs

val verifyScenes = tasks.register("verifyScenes") {
    group = "verification"
    description = "Render each demo module and validate its framebuffer"
}

val renderer = providers.gradleProperty("arc.application").getOrElse("vulkan")
val host = providers.gradleProperty("arc.window").getOrElse("sdl")
val validate = providers.gradleProperty("arc.vulkan.validation").getOrElse("false")
val frames = providers.gradleProperty("arc.demo.frames").orNull
val destination = layout.buildDirectory.map { output ->
    require(renderer in setOf("vulkan", "opengl", "opengles")) { "Unsupported demo renderer $renderer" }
    require(host in setOf("glfw", "sdl")) { "Unsupported demo window $host" }
    output.dir("reports/scenes/$host-$renderer")
}
val entries = mapOf(
    "lighting" to "arc.demo.LightingDemoKt",
    "instancing" to "arc.demo.InstancingDemoKt",
    "raytracing" to "arc.demo.RayTracingDemoKt",
    "path-tracing" to "arc.demo.PathTracingDemoKt",
    "compute" to "arc.demo.ComputeDemoKt",
    "shadows" to "arc.demo.ShadowsDemoKt",
    "render-graph" to "arc.demo.RenderGraphDemoKt",
    "sound" to "arc.demo.SoundDemoKt",
    "input" to "arc.demo.InputDemoKt"
)
val vulkanOnly = setOf("raytracing", "path-tracing", "compute")
val names = entries.keys.filter { renderer == "vulkan" || it !in vulkanOnly }.sorted()
val template = layout.projectDirectory.file("gallery.html")

val sceneIndex = tasks.register("sceneIndex") {
    group = "documentation"
    description = "Index the last successful captures for the selected window and renderer"
    inputs.file(template)
    inputs.property("scenes", names)
    inputs.files(names.map { destination.map { dir -> dir.file("$it.png") } })
    outputs.file(destination.map { it.file("index.html") })
    doLast {
        val cards = names.joinToString("\n") { name ->
            """<a href="$name.png"><img alt="$name" src="$name.png"><span>$name</span><code>:demos:$name:runDemo</code></a>"""
        }
        val page = template.asFile.readText().replace("{{title}}", "Arc / $host / $renderer").replace("{{cards}}", cards)
        destination.get().file("index.html").asFile.writeText(page)
    }
}
verifyScenes.configure { dependsOn(sceneIndex) }

// Compare the most recent screenshots only after all three runs have completed.
tasks.register("compareScenes") {
    group = "verification"
    description = "Compare RGB channels of the six portable SDL demos against their Vulkan captures"
    val folder = layout.buildDirectory.dir("reports/scenes")
    val tolerance = providers.gradleProperty("arc.demo.tolerance").map(String::toInt).orElse(0)
    val portable = entries.keys - vulkanOnly
    doLast {
        val limit = tolerance.get()
        require(limit in 0..255) { "RGB tolerance must be in 0..255" }
        val root = folder.get().asFile
        val mismatches = mutableListOf<String>()
        for (scene in portable.sorted()) {
            val baseline = root.resolve("sdl-vulkan/$scene.png")
            check(baseline.isFile) { "Run :demos:verifyScenes for SDL and Vulkan first" }
            val reference = checkNotNull(ImageIO.read(baseline))
            val width = reference.width
            val height = reference.height
            val source = reference.getRGB(0, 0, width, height, null, 0, width)

            for (api in listOf("opengl", "opengles")) {
                val file = root.resolve("sdl-$api/$scene.png")
                check(file.isFile) { "Run :demos:verifyScenes -Parc.application=$api first" }
                val candidate = checkNotNull(ImageIO.read(file))
                check(candidate.width == width && candidate.height == height) { "Size mismatch for $file" }
                val pixels = candidate.getRGB(0, 0, width, height, null, 0, width)
                var peak = 0
                for (i in pixels.indices) {
                    for (shift in 0..16 step 8) {
                        val delta = ((source[i] ushr shift) and 255) - ((pixels[i] ushr shift) and 255)
                        peak = maxOf(peak, abs(delta))
                    }
                }

                logger.lifecycle("$scene / $api / maximum RGB difference = $peak")
                if (peak > limit) mismatches.add("$scene / $api = $peak")
            }
        }

        check(mismatches.isEmpty()) { "RGB difference exceeds $limit in ${mismatches.joinToString()}" }
    }
}

// Each demo owns its Kotlin entry point. The launcher and verification settings are shared.
subprojects {
    val entry = entries[name] ?: return@subprojects
    val scene = name
    pluginManager.withPlugin("java") {
        val sources = extensions.getByType<SourceSetContainer>()
        val run = tasks.register<JavaExec>("runDemo") {
            group = "application"
            description = "Open $scene in a resizable Arc window"
            classpath = sources.named("main").get().runtimeClasspath
            mainClass.set(entry)
            workingDir(rootDir)
            systemProperty("arc.scene", scene)
            systemProperty("arc.window", host)
            systemProperty("arc.application", renderer)
            systemProperty("arc.vulkan.validation", validate)
            if (frames != null) systemProperty("arc.demo.frames", frames)
            if (renderer == "opengles" && System.getProperty("os.name").startsWith("Windows")) {
                systemProperty("org.lwjgl.librarypath", rootProject.file("natives").absolutePath)
                systemProperty("java.library.path", rootProject.file("natives").absolutePath)
            }
            if (System.getProperty("os.name").startsWith("Mac")) jvmArgs("-XstartOnFirstThread")
        }

        val verify = tasks.register<JavaExec>("verifyScene") {
            group = "verification"
            description = "Render $scene in a hidden window at a reproducible time"
            val launcher = run.get()
            classpath = launcher.classpath
            mainClass.set(launcher.mainClass)
            workingDir(launcher.workingDir)
            systemProperties(launcher.systemProperties)
            jvmArgs(launcher.jvmArgs.orEmpty())
            if (scene == "sound") environment("ALSOFT_DRIVERS", "null")
            systemProperty("arc.demo.frames", 6)
            doFirst { systemProperty("arc.demo.capture", destination.get().asFile) }
        }
        if (scene in names) verifyScenes.configure { dependsOn(verify) }
        sceneIndex.configure { mustRunAfter(verify) }
    }
}
