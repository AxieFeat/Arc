package arc

import arc.util.provider.ObjectProvider
import arc.util.provider.TypeNotFoundException
import kotlin.reflect.KClass

/**
 * A complete set of bindings can be prepared before it becomes visible to Arc.single().
 */
@Suppress("UNCHECKED_CAST") // The registered class token determines the value type.
internal class ObjectBindings(private val strict: Boolean = false) : ObjectProvider {

    private val storage = providerDefaults()
    private val singletons = storage.singletons
    private val factories = storage.factories

    override fun <T : Any> provideSingle(type: KClass<T>): T {
        return singletons[type] as? T ?: throw TypeNotFoundException("Type $type has no object registered!")
    }

    override fun <T : Any> provideFactory(type: KClass<T>): T {
        return (factories[type] ?: throw TypeNotFoundException("Type $type has no factory registered!")).invoke() as T
    }

    operator fun contains(type: KClass<*>): Boolean = type in singletons || type in factories

    override fun <T : Any> register(type: KClass<T>, obj: T, overwrite: Boolean) {
        require((overwrite && !strict) || type !in this) { "Duplicate registration for type $type!" }
        factories.remove(type)
        singletons[type] = obj
    }

    override fun <T : Any> register(type: KClass<T>, factory: () -> T, overwrite: Boolean) {
        require((overwrite && !strict) || type !in this) { "Duplicate registration for type $type!" }
        singletons.remove(type)
        factories[type] = factory
    }

    fun withDriver(driver: ObjectBindings, application: Application.Provider): ObjectBindings {
        val conflict = driver.singletons.keys.firstOrNull { it in this } ?: driver.factories.keys.firstOrNull { it in this }
        require(conflict == null) { "Driver conflicts with an existing registration for $conflict" }

        val result = ObjectBindings()
        result.singletons.putAll(singletons)
        result.singletons.putAll(driver.singletons)
        result.singletons[Application.Provider::class] = application
        result.factories.putAll(factories)
        result.factories.putAll(driver.factories)
        return result
    }
}
