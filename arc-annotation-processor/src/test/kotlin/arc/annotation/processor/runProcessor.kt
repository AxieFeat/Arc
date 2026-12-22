package arc.annotation.processor

import arc.annotations.ImmutableType
import com.google.devtools.ksp.impl.CommandLineKSPLogger
import com.google.devtools.ksp.impl.KotlinSymbolProcessing
import com.google.devtools.ksp.processing.KSPJvmConfig
import com.google.devtools.ksp.processing.SymbolProcessorProvider as KspProvider
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.symbol.FileLocation
import com.google.devtools.ksp.symbol.KSNode
import org.jetbrains.annotations.ApiStatus
import java.io.File

internal fun runProcessor(directory: File, source: String, vararg otherProviders: KspProvider): ProcessorResult {
    val sourceDirectory = directory.resolve("src").apply { mkdirs() }
    sourceDirectory.resolve("Fixture.kt").writeText("""
        package fixture
        import arc.annotations.ImmutableType
        import arc.annotations.InternalApi
        import arc.annotations.TypeFactory
    """.trimIndent() + "\n" + source.trimIndent())

    val config = KSPJvmConfig.Builder().apply {
        moduleName = "fixture"
        sourceRoots = listOf(sourceDirectory)
        libraries = listOf(Unit::class.java, ImmutableType::class.java, ApiStatus::class.java).map {
            File(it.protectionDomain.codeSource.location.toURI())
        }
        projectBaseDir = directory
        outputBaseDir = directory.resolve("out")
        cachesDir = directory.resolve("cache")
        classOutputDir = outputBaseDir.resolve("classes")
        kotlinOutputDir = outputBaseDir.resolve("kotlin")
        javaOutputDir = outputBaseDir.resolve("java")
        resourceOutputDir = outputBaseDir.resolve("resources")
        jdkHome = File(System.getProperty("java.home"))
        apiVersion = "2.0"
        languageVersion = "2.0"
        jvmTarget = "21"
        allWarningsAsErrors = true
    }.build()

    val diagnostics = mutableListOf<String>()
    val logger = object : KSPLogger by CommandLineKSPLogger() {
        override fun error(message: String, symbol: KSNode?) {
            check(symbol?.location is FileLocation) { "Expected a source location: $message" }
            diagnostics.add(message)
        }

        override fun warn(message: String, symbol: KSNode?) {
            diagnostics.add(message)
        }
    }
    val exitCode = KotlinSymbolProcessing(config, listOf(SymbolProcessorProvider(), *otherProviders), logger).execute()
    return ProcessorResult(exitCode, diagnostics)
}
