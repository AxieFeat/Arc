import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile

// Only DXIL consumers need the compiler. Never load DXC into the application process.
val version = "1.8.2505.32"
val hash = "c6e82b70c14552f1dd58e4a79c93eeab1567eeb0a9ee63a51564c410429bce3e"
val name = "microsoft.direct3d.dxc"
val archive = rootProject.layout.buildDirectory.file("$name.$version.nupkg")
val compiler = layout.buildDirectory.dir("tools/dxc-$version")
val offline = gradle.startParameter.isOffline
val prepare = tasks.register("prepareDxc") {
    inputs.property("checksum", hash)
    outputs.dir(compiler)

    doLast {
        val file = archive.get().asFile
        if (!file.exists()) {
            check(!offline) { "Missing $file. Run prepareDxc once without --offline." }
            file.parentFile.mkdirs()
            val url = URI("https://api.nuget.org/v3-flatcontainer/$name/$version/${file.name}").toURL()
            url.openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
        }

        val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
        check(digest.joinToString("") { "%02x".format(it) } == hash) { "Invalid DXC package checksum" }
        val destination = compiler.get().asFile
        destination.mkdirs()
        ZipFile(file).use { zip ->
            for (item in listOf("dxc.exe", "dxcompiler.dll", "dxil.dll")) {
                zip.getInputStream(zip.getEntry("build/native/bin/x64/$item")).use { stream ->
                    destination.resolve(item).outputStream().use { stream.copyTo(it) }
                }
            }
        }
    }
}

val directory = file("desktopMain/resources/direct")
val output = layout.buildDirectory.dir("generated/arcDxil")
val compile = tasks.register("compileDxil") {
    group = "build"
    description = "Compile Direct3D shader packages into DXIL"
}

directory.listFiles().orEmpty().filter { it.extension == "hlsl" }.forEach { source ->
    val stages = when {
        source.name.endsWith(".cs.hlsl") -> mapOf("cs" to "cs_6_0")
        source.name.endsWith(".query.hlsl") -> mapOf("cs" to "cs_6_5")
        source.name.endsWith(".rt.hlsl") -> mapOf("lib" to "lib_6_3")
        else -> mapOf("vs" to "vs_6_0", "ps" to "ps_6_0")
    }
    for ((stage, profile) in stages) {
        val base = source.nameWithoutExtension
        val artifact = output.get().file("direct/$base.$stage.dxil").asFile
        val task = tasks.register<Exec>("compileDxil${base.replace(".", "_")}_$stage") {
            dependsOn(prepare)
            inputs.file(source)
            inputs.property("compiler", hash)
            outputs.file(artifact)
            doFirst { artifact.parentFile.mkdirs() }
            commandLine(compiler.get().file("dxc.exe").asFile, "-O3", "-WX", "-T", profile, "-Fo", artifact, source)
            if (stage != "lib") args("-E", "${stage.uppercase()}Main")
        }
        compile.configure { dependsOn(task) }
    }
}
