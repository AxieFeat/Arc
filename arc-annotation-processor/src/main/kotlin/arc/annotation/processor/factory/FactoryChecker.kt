package arc.annotation.processor.factory

import arc.annotation.processor.util.ContextualVisitor
import arc.annotation.processor.util.VisitorContext
import arc.annotations.InternalApi
import com.google.devtools.ksp.KspExperimental
import com.google.devtools.ksp.getDeclaredFunctions
import com.google.devtools.ksp.getDeclaredProperties
import com.google.devtools.ksp.isAnnotationPresent
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import org.jetbrains.annotations.ApiStatus

object FactoryChecker : ContextualVisitor() {

    @OptIn(KspExperimental::class)
    override fun visitClassDeclaration(classDeclaration: KSClassDeclaration, data: VisitorContext) {
        fun report(message: String) {
            data.logger.error("Type factory ${classDeclaration.simpleName.asString()} $message.", classDeclaration)
        }

        if (classDeclaration.parentDeclaration !is KSClassDeclaration) report("must be a member type")
        if (classDeclaration.classKind != ClassKind.INTERFACE) report("must be an interface")
        if (!classDeclaration.isAnnotationPresent(InternalApi::class) && !classDeclaration.isAnnotationPresent(ApiStatus.Internal::class)) {
            report("must be marked with @InternalApi or @ApiStatus.Internal")
        }
        if (classDeclaration.getDeclaredProperties().any()) report("must not declare properties")
        if (classDeclaration.getDeclaredFunctions().none()) report("must declare at least one factory function")
    }
}
