import java.util.Properties

// Keep failures and unavailable adapters in the report. An older pass cannot replace them.
val roadmap = rootProject.file("docs/roadmap")
val reports = layout.buildDirectory.dir("reports/samples")
val output = layout.buildDirectory.dir("reports/release")

tasks.register("releaseMatrix") {
    group = "verification"
    description = "Validate the roadmap links and collect every recorded desktop run, including failed attempts"
    inputs.files(fileTree(roadmap) { include("**/*.md") })
    inputs.files(fileTree(reports) { include("**/result.properties") })
    outputs.dir(output)
    doLast {
        val destination = output.get().asFile.apply { mkdirs() }
        val requirements = Regex("""\[([A-Z]+-\d\d)]\(([^#)]+)#([^)]+)\)""")
        val slices = Regex("""\[(S\d\d)]\(slices/(S\d\d)\.md\)""")
        val covered = mutableSetOf<String>()
        val cards = (1..42).associate { number ->
            val id = "S" + number.toString().padStart(2, '0')
            id to roadmap.resolve("slices/$id.md").readText()
        }
        val references = cards.mapValues { (_, text) ->
            requirements.findAll(text).map { it.value }.toSet()
        }
        val mapped = cards.mapValues { mutableSetOf<String>() }
        val rows = mutableListOf("requirement\tsource\tcards\topenCards\tstatus")
        for (line in roadmap.resolve("traceability.md").readLines()) {
            if (!line.startsWith("| [")) continue
            val (id, file, anchor) = checkNotNull(requirements.find(line)) { line }.destructured
            check(covered.add(id)) { "Duplicate requirement $id" }
            val source = roadmap.resolve(file).readText()
            check("id=\"$anchor\"" in source && ("**$id." in source || "</a>$id |" in source)) { "Broken requirement $id" }
            val linked = slices.findAll(line).map { match ->
                val (label, name) = match.destructured
                check(label == name && name in cards) { "Invalid card $name for $id" }
                check(mapped.getValue(name).add("[$id](../$file#$anchor)")) { "Duplicate link from $id to $name" }
                name
            }.toList()
            check(linked.isNotEmpty()) { "No implementation card for $id" }
            val open = linked.filter { "- [ ]" in cards.getValue(it) }
            val status = if (open.isEmpty()) "REVIEW_EVIDENCE" else "OPEN"
            rows += listOf(id, "$file#$anchor", linked.joinToString(), open.joinToString(), status).joinToString("\t")
        }
        for ((card, expected) in mapped) {
            val actual = references.getValue(card)
            check(actual == expected) { "$card missing links ${expected - actual}, unmapped links ${actual - expected}" }
        }
        val all = roadmap.listFiles().orEmpty().filter { it.name.matches(Regex("""\d\d-.*\.md""")) }.flatMap { chapter ->
            Regex("""<a id="[a-z]+-\d\d"></a>(?:\*\*)?([A-Z]+-\d\d)""").findAll(chapter.readText()).map { it.groupValues[1] }
        }.toSet()
        check(covered == all && covered.isNotEmpty()) { "Unmapped: ${all - covered}, unknown: ${covered - all}" }
        destination.resolve("requirements.tsv").writeText(rows.joinToString("\n", postfix = "\n"))

        val root = reports.get().asFile
        val runs = root.walkTopDown().filter { it.name == "result.properties" }.sortedBy { it.path }
        destination.resolve("runs.tsv").bufferedWriter().use { writer ->
            val keys = listOf("sample", "seed", "status", "os", "window", "windowVersion", "gpu", "backend", "version", "enabled", "reason")
            writer.appendLine(keys.joinToString("\t") + "\tfile")
            for (file in runs) {
                val result = Properties().apply { file.reader().use { load(it) } }
                val fields = keys.map { result.getProperty(it, "").replace(Regex("""[\t\r\n]"""), " ") }
                writer.appendLine((fields + file.relativeTo(root).invariantSeparatorsPath).joinToString("\t"))
            }
        }
        logger.lifecycle("Mapped ${covered.size} requirements across ${cards.size} slices in $destination")
    }
}
