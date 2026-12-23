package arc.annotation.processor.immutable

import arc.annotation.processor.util.ContextualVisitor
import arc.annotation.processor.util.VisitorContext
import com.google.devtools.ksp.KspExperimental
import com.google.devtools.ksp.isAnnotationPresent
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.Modifier

object ImmutabilityChecker : ContextualVisitor() {

    @OptIn(KspExperimental::class)
    override fun visitClassDeclaration(classDeclaration: KSClassDeclaration, data: VisitorContext) {
        val name = classDeclaration.simpleName.asString()
        when (classDeclaration.classKind) {
            ClassKind.CLASS -> {
                if (Modifier.DATA !in classDeclaration.modifiers || !classDeclaration.isAnnotationPresent(JvmRecord::class)) {
                    data.logger.error("Immutable class $name must be a data class annotated with @JvmRecord.", classDeclaration)
                }
            }
            ClassKind.INTERFACE -> {
                // Only properties need checking for interfaces.
            }
            else -> {
                data.logger.error("Immutable type $name must be an interface or a data class annotated with @JvmRecord.", classDeclaration)
                return
            }
        }

        for (property in classDeclaration.getAllProperties()) {
            if (property.isMutable) {
                val source = if (property.parentDeclaration == classDeclaration) property else classDeclaration
                data.logger.error("Property ${property.simpleName.asString()} in immutable type $name must be read-only.", source)
            }
        }
    }
}
