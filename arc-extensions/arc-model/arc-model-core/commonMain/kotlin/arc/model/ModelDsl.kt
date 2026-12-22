package arc.model

/** Limits implicit receivers to the current model, cube or face builder. */
@DslMarker
@Target(AnnotationTarget.TYPE)
@Retention(AnnotationRetention.BINARY)
annotation class ModelDsl
