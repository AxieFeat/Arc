package arc.samples

import org.slf4j.LoggerFactory
import org.slf4j.spi.SLF4JServiceProvider
import java.nio.file.Files
import java.nio.file.Path
import java.util.ServiceLoader

/** Check the consumer's own service loader and selected logger factory without opening a graphics device. */
internal object LoggingProbe {

    private const val CLASSIC = "ch.qos.logback.classic.spi.LogbackServiceProvider"

    @JvmStatic
    fun main(args: Array<String>) {
        val providers = ServiceLoader.load(SLF4JServiceProvider::class.java).stream().map { it.type() }.toList()
        val names = providers.map { it.name }
        println("SLF4J providers: $names")
        if (args.single() == "nop") {
            check(names.isEmpty()) { "Unexpected SLF4J providers: $names" }
            check(LoggingProbe::class.java.classLoader.getResource("ch/qos/logback/core/Context.class") == null) {
                "Logback Core leaked into the unbound consumer"
            }
            val factory = LoggerFactory.getILoggerFactory().javaClass.name
            check(factory == "org.slf4j.helpers.NOPLoggerFactory") { "Unexpected SLF4J factory: $factory" }
            println("SLF4J factory: $factory")
            return
        }

        check(names == listOf(CLASSIC)) { "Expected only the Logback service provider, found $names" }

        val origin = providers.single().protectionDomain.codeSource.location.toURI()
        check(Files.isSameFile(Path.of(origin), Path.of(args.single()))) { "Unexpected SLF4J provider origin: $origin" }
        val factory = LoggerFactory.getILoggerFactory().javaClass.name
        check(factory == "ch.qos.logback.classic.LoggerContext") { "Unexpected SLF4J factory: $factory" }
        println("SLF4J factory: $factory from $origin")
    }
}
