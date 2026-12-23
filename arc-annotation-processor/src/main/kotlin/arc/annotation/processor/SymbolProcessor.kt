package arc.annotation.processor

import arc.annotation.processor.factory.FactoryChecker
import arc.annotation.processor.immutable.ImmutabilityChecker
import arc.annotation.processor.util.ContextualVisitor
import arc.annotation.processor.util.VisitorContext
import arc.annotations.ImmutableType
import arc.annotations.TypeFactory
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.validate

class SymbolProcessor(private val environment: SymbolProcessorEnvironment) : SymbolProcessor {

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val context = VisitorContext(resolver, environment.logger)
        return buildList {
            visitAnnotatedWith(ImmutableType::class.java.name, context, ImmutabilityChecker, this)
            visitAnnotatedWith(TypeFactory::class.java.name, context, FactoryChecker, this)
        }
    }

    private fun visitAnnotatedWith(annotation: String, context: VisitorContext, visitor: ContextualVisitor, deferred: MutableList<KSAnnotated>) {
        for (symbol in context.resolver.getSymbolsWithAnnotation(annotation)) {
            if (symbol.validate()) {
                symbol.accept(visitor, context)
            } else {
                deferred.add(symbol)
            }
        }
    }
}
