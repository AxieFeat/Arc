@file:kotlin.jvm.JvmName("ShaderCompilerKt")

package arc.vk.shader

import arc.shader.ShaderPackage
import org.lwjgl.util.shaderc.Shaderc
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

private val projectionHash by lazy {
    val type = VulkanShaderSource::class.java
    val code = checkNotNull(type.getResourceAsStream("VulkanShaderSource.class")).use { it.readBytes() }
    MessageDigest.getInstance("SHA-256").digest(code).toHexString()
}

internal fun main(args: Array<String>) {
    val output = File(args.first(), "arc/shaders").apply { mkdirs() }
    val names = mutableSetOf<String>()
    val compiler = Shaderc.shaderc_compiler_initialize()
    check(compiler != 0L)
    try {
        for (root in args.drop(1).map(::File)) {
            for (file in root.walkTopDown().filter { it.extension == "vsh" }) {
                val name = file.nameWithoutExtension
                require(names.add(name)) { "Duplicate shader package $name" }
                compilePair(compiler, file, File(output, "$name.arc.shaders"))
            }
        }
        output.listFiles()?.filter { it.name.endsWith(".arc.shaders") && it.name.removeSuffix(".arc.shaders") !in names }
            ?.forEach { Files.delete(it.toPath()) }
    } finally {
        Shaderc.shaderc_compiler_release(compiler)
    }
}

private fun compilePair(compiler: Long, vertex: File, output: File) {
    val fragment = File(vertex.parentFile, "${vertex.nameWithoutExtension}.fsh")
    val vs = expand(vertex, emptySet())
    val fs = expand(fragment, emptySet())
    val version = "${ShaderPackage.VERSION}:$projectionHash:${org.lwjgl.Version.getVersion()}"
    val hash = MessageDigest.getInstance("SHA-256").digest("$version\u0000$vs\u0000$fs".toByteArray()).toHexString()
    if (output.exists() && DataInputStream(output.inputStream()).use {
            it.readUTF() == ShaderPackage.VERSION && it.readUTF() == hash
        }) return

    val projection = VulkanShaderSource(vs, fs, ShaderPackage.PUSH_LIMIT)
    val temporary = Files.createTempFile(output.parentFile.toPath(), "stage", ".tmp")
    try {
        DataOutputStream(Files.newOutputStream(temporary).buffered()).use { data ->
            data.writeUTF(ShaderPackage.VERSION)
            data.writeUTF(hash)
            data.writeStage(vertex, vs, compile(compiler, projection.vertexCode, Shaderc.shaderc_glsl_vertex_shader, vertex.name))
            data.writeStage(fragment, fs, compile(compiler, projection.fragmentCode, Shaderc.shaderc_glsl_fragment_shader, fragment.name))
        }
        Files.move(temporary, output.toPath(), StandardCopyOption.REPLACE_EXISTING)
        println("Compiled ${output.name}")
    } finally {
        Files.deleteIfExists(temporary)
    }
}

private fun DataOutputStream.writeStage(file: File, source: String, binary: ByteArray) {
    writeUTF(file.name)
    writeUTF(source)
    writeUTF(source.replace("#version 410", "#version 300 es\nprecision highp float;\nprecision highp int;"))
    writeInt(binary.size)
    write(binary)
}

private fun expand(file: File, parents: Set<File>): String {
    val path = file.canonicalFile
    require(path !in parents) { "Include cycle: ${parents.joinToString()} -> $path" }
    return path.readLines().mapIndexed { index, line ->
        if (line.trimStart().startsWith("#include ")) {
            val child = File(path.parentFile, line.substringAfter('"').substringBefore('"'))
            require(child.isFile) { "$path:${index + 1}: missing include $child" }
            expand(child, parents + path)
        } else {
            line
        }
    }.joinToString("\n")
}

private fun compile(compiler: Long, source: String, kind: Int, file: String): ByteArray {
    val options = Shaderc.shaderc_compile_options_initialize()
    check(options != 0L)
    try {
        Shaderc.shaderc_compile_options_set_auto_map_locations(options, true)
        val result = Shaderc.shaderc_compile_into_spv(compiler, source, kind, file, "main", options)
        check(result != 0L) { "shaderc failed on $file" }
        try {
            check(Shaderc.shaderc_result_get_compilation_status(result) == Shaderc.shaderc_compilation_status_success) {
                "$file [Vulkan]: ${Shaderc.shaderc_result_get_error_message(result)}"
            }
            val bytes = checkNotNull(Shaderc.shaderc_result_get_bytes(result))
            return ByteArray(bytes.remaining()).also { bytes.get(it) }
        } finally {
            Shaderc.shaderc_result_release(result)
        }
    } finally {
        Shaderc.shaderc_compile_options_release(options)
    }
}
