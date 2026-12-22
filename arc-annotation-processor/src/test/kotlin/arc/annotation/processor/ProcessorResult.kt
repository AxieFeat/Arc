package arc.annotation.processor

import com.google.devtools.ksp.impl.KotlinSymbolProcessing.ExitCode

internal class ProcessorResult(val exitCode: ExitCode, val diagnostics: List<String>)
