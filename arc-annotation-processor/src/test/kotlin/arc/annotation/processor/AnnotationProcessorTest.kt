package arc.annotation.processor

import com.google.devtools.ksp.impl.KotlinSymbolProcessing.ExitCode
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor as KspProcessor
import com.google.devtools.ksp.processing.SymbolProcessorProvider as KspProvider
import com.google.devtools.ksp.symbol.KSAnnotated
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AnnotationProcessorTest {

    @Test
    fun acceptsOrdinaryGettersRecordsAndNestedFactories(@TempDir directory: File) {
        val result = runProcessor(directory, """
            @ImmutableType interface Frame {
                val bytes: ByteArray
                val isVisible: Boolean
                @InternalApi @TypeFactory interface Factory { fun create(): Frame }
            }
            @ImmutableType @JvmRecord data class Dimensions(val width: Int, val height: Int)
        """)

        assertEquals(ExitCode.OK, result.exitCode, result.diagnostics.toString())
        assertTrue(result.diagnostics.isEmpty())
    }

    @Test
    fun identifiesDeclaredAndInheritedMutableProperties(@TempDir directory: File) {
        val result = runProcessor(directory, """
            interface Writable { var inherited: Int }
            @ImmutableType interface Frame : Writable { var local: Int }
        """)

        assertEquals(ExitCode.PROCESSING_ERROR, result.exitCode)
        assertEquals(setOf(
            "Property local in immutable type Frame must be read-only.",
            "Property inherited in immutable type Frame must be read-only.",
        ), result.diagnostics.toSet())
    }

    @Test
    fun rechecksAnUnresolvedSupertypeAfterGeneration(@TempDir directory: File) {
        val generator = KspProvider { environment ->
            object : KspProcessor {
                private var generated = false

                override fun process(resolver: Resolver): List<KSAnnotated> {
                    if (!generated) {
                        generated = true
                        environment.codeGenerator.createNewFile(Dependencies.ALL_FILES, "fixture", "Generated").bufferedWriter().use {
                            it.write("package fixture\ninterface Generated { var inherited: Int }")
                        }
                    }
                    return emptyList()
                }
            }
        }
        val result = runProcessor(directory, "@ImmutableType interface Frame : Generated", generator)

        assertEquals(ExitCode.PROCESSING_ERROR, result.exitCode)
        assertEquals(listOf("Property inherited in immutable type Frame must be read-only."), result.diagnostics)
    }

    @Test
    fun reportsInvalidClassAndFactoryTogether(@TempDir directory: File) {
        val result = runProcessor(directory, """
            @ImmutableType data class Size(val width: Int)
            @TypeFactory interface Broken { val property: Int }
        """)

        assertEquals(ExitCode.PROCESSING_ERROR, result.exitCode)
        assertEquals(setOf(
            "Immutable class Size must be a data class annotated with @JvmRecord.",
            "Type factory Broken must be a member type.",
            "Type factory Broken must be marked with @InternalApi or @ApiStatus.Internal.",
            "Type factory Broken must not declare properties.",
            "Type factory Broken must declare at least one factory function.",
        ), result.diagnostics.toSet())
    }

    @Test
    fun unannotatedInputIsNotAWarning(@TempDir directory: File) {
        val result = runProcessor(directory, "interface Unannotated")

        assertEquals(ExitCode.OK, result.exitCode, result.diagnostics.toString())
        assertTrue(result.diagnostics.isEmpty())
    }
}
