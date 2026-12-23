# Checking Arc's Kotlin source layout

Run `./gradlew auditStyle` (`gradlew.bat auditStyle` on Windows). The task uses the Kotlin parser shipped with the pinned Gradle distribution, not a second compiler download. It scans Kotlin sources in every target and the build logic, skipping generated output and caches. Findings go to `build/reports/style/findings.tsv`, with the relative file path, one-based line, rule and message. Use `-Parc.style.strict=true` to fail the command when the report has findings.

This task checks Kotlin **syntax**, an explicit package, and the repository's naming convention for type/utility files. Platform suffixes, helper functions sharing a file with its private primary class, and compatibility `typealias` helpers are supported. It does **not** resolve symbols, type-check the program, or implement Detekt. Use the module's Detekt and compilation/test tasks for those checks; the complete contributor rules are in [AGENTS.md](../../AGENTS.md).
