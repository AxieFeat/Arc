package arc.device

/** Formats optional startup diagnostics without turning missing OS or native telemetry into a renderer failure. */
internal fun Device.describeHardware(): String {
    val processor = diagnosticName { cpu.name }
    val graphics = diagnosticName { usedGpu.name }
    return "CPU | GPU: [$processor | $graphics]"
}

private inline fun diagnosticName(read: () -> String): String = try {
    read().trim().ifEmpty { "unknown" }
} catch (failure: RuntimeException) {
    "unavailable (${failure.javaClass.simpleName})"
} catch (failure: LinkageError) {
    "unavailable (${failure.javaClass.simpleName})"
}
