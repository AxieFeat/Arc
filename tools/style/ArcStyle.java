import org.jetbrains.kotlin.cli.FrontendConfigurationKeysKt;
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles;
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment;
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer;
import org.jetbrains.kotlin.com.intellij.psi.PsiElement;
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement;
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil;
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar;
import org.jetbrains.kotlin.config.CompilerConfiguration;
import org.jetbrains.kotlin.lexer.KtTokens;
import org.jetbrains.kotlin.psi.KtClassOrObject;
import org.jetbrains.kotlin.psi.KtFile;
import org.jetbrains.kotlin.psi.KtNamedDeclaration;
import org.jetbrains.kotlin.psi.KtPsiFactory;
import org.jetbrains.kotlin.psi.KtTypeAlias;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Syntax and source-file layout checks. Detekt remains authoritative for its configured rule sets. */
final class ArcStyle {

    private record Finding(String path, int line, String rule, String message) { }

    public static void main(String[] args) throws IOException {
        if (args.length < 1 || args.length > 2 || (args.length == 2 && !"--strict".equals(args[1]))) {
            throw new IllegalArgumentException("Usage: ArcStyle.java REPORT.tsv [--strict]; read NUL-separated Kotlin paths from stdin");
        }
        var manifest = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        if (manifest.isEmpty()) throw new IllegalArgumentException("No Kotlin sources supplied on stdin");
        var paths = manifest.split("\0");

        var findings = new ArrayList<Finding>();
        var disposable = Disposer.newDisposable();
        try {
            var configuration = new CompilerConfiguration();
            FrontendConfigurationKeysKt.setExtensionsStorage(configuration, new CompilerPluginRegistrar.ExtensionStorage());
            var environment = KotlinCoreEnvironment.createForProduction(
                    disposable, configuration, EnvironmentConfigFiles.JVM_CONFIG_FILES);
            var parser = new KtPsiFactory(environment.getProject(), false);
            for (var path : paths) {
                var source = Path.of(path);
                var file = parser.createFile(source.getFileName().toString(), Files.readString(source).replace("\r\n", "\n"));
                inspect(path, file, findings);
            }
        } finally {
            Disposer.dispose(disposable);
        }

        var report = Path.of(args[0]).toAbsolutePath();
        Files.createDirectories(report.getParent());
        findings.sort(Comparator.comparing(Finding::path).thenComparingInt(Finding::line)
                .thenComparing(Finding::rule).thenComparing(Finding::message));
        try (var writer = Files.newBufferedWriter(report)) {
            writer.write("path\tline\trule\tmessage\n");
            for (var finding : findings) {
                writeFinding(writer, finding);
            }
        }
        System.out.printf("Arc style: %d Kotlin files, %d findings. Report: %s%n", paths.length, findings.size(), report);
        if (args.length == 2 && !findings.isEmpty()) System.exit(1);
    }

    private static void inspect(String path, KtFile file, List<Finding> findings) {
        for (var error : PsiTreeUtil.findChildrenOfType(file, PsiErrorElement.class)) {
            report(path, file, error, "Syntax", error.getErrorDescription(), findings);
        }
        if (file.getPackageFqName().isRoot()) {
            report(path, file, file, "MissingPackage", "Add an explicit package declaration.", findings);
        }

        // The conventional platform suffix in files such as providerDefaults.ios.kt does not change the Kotlin name.
        String stem = file.getName().split("\\.", 2)[0];
        var types = file.getDeclarations().stream()
                .filter(declaration -> declaration instanceof KtClassOrObject || declaration instanceof KtTypeAlias)
                .map(declaration -> (KtNamedDeclaration) declaration)
                .toList();
        // A private implementation can also be the primary type, with a top-level entry point in the same file.
        if (types.stream().anyMatch(type -> stem.equals(type.getName()))) return;
        // Compatibility typealiases may live in a lowerCamelCase helper; unlike a class they do not declare a new type.
        var visibleType = types.stream()
                .filter(type -> type instanceof KtClassOrObject && !type.hasModifier(KtTokens.PRIVATE_KEYWORD))
                .findFirst();
        if (visibleType.isPresent()) {
            report(path, file, visibleType.get(), "TypeFileName", "Name the Kotlin file after its primary type.", findings);
        } else if (!file.getDeclarations().isEmpty() && !stem.isEmpty() && !Character.isLowerCase(stem.codePointAt(0))) {
            report(path, file, file.getDeclarations().getFirst(), "HelperFileName", "Use lowerCamelCase for a top-level helper file.", findings);
        }
    }

    private static void report(String path, KtFile file, PsiElement element, String rule, String message, List<Finding> findings) {
        var document = file.getViewProvider().getDocument();
        int line = document == null ? 1 : document.getLineNumber(element.getTextOffset()) + 1;
        findings.add(new Finding(path, line, rule, message));
    }

    private static void writeFinding(Writer writer, Finding finding) throws IOException {
        writer.write(field(finding.path()) + '\t' + finding.line() + '\t' + finding.rule() + '\t' + field(finding.message()) + '\n');
    }

    private static String field(String value) {
        return value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }
}
