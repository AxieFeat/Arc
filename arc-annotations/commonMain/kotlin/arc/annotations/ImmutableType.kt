package arc.annotations

/**
 * Marks an interface with a read-only property API, or a data class annotated with `@JvmRecord`.
 * Declared and inherited properties must be `val`; normal Kotlin getters are supported.
 * This is a shallow contract: the processor does not check the mutability of the objects returned by those properties.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class ImmutableType
