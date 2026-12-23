package arc.model

/** Limits implicit receivers to the current model, group, cube, face or animation builder. */
@DslMarker
@Target(AnnotationTarget.TYPE)
@Retention(AnnotationRetention.BINARY)
annotation class ModelDsl
