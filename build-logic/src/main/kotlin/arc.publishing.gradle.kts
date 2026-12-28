import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Publishes library modules locally with -PpublishingVersion or the existing version fallback.
 * Only -PpublishRemote=true registers GitHub Packages and Reposilite destinations.
 * Setting skipPublishing=true disables both modes.
 */
if (!isPublishingSkipped()) {
    if (!pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform")) {
        pluginManager.apply("arc.base")
    }
    pluginManager.apply("maven-publish")

    val publishingVersion = providers.gradleProperty("publishingVersion")
        .orElse(providers.environmentVariable("PUBLISHING_VERSION"))
        .orElse(providers.environmentVariable("GITHUB_SHA").map { it.take(7) })
        .orElse(providers.provider { shortGitCommitHash(rootProject.layout.projectDirectory.asFile) ?: version.toString() })

    // Project dependencies must use the same version as their published artifacts.
    version = publishingVersion.get()

    val publishRemote = providers.gradleProperty("publishRemote").orNull == "true"
    val githubRepository = providers.gradleProperty("githubRepository")
        .orElse(providers.environmentVariable("GITHUB_REPOSITORY"))
        .orElse("AxieFeat/${rootProject.name}")

    val githubActor = providers.gradleProperty("gpr.user")
        .orElse(providers.environmentVariable("GITHUB_ACTOR"))
        .orElse(providers.environmentVariable("GITHUB_REPOSITORY_OWNER"))

    val githubToken = providers.gradleProperty("gpr.key")
        .orElse(providers.environmentVariable("GITHUB_TOKEN"))

    val reposiliteChannel = providers.gradleProperty("reposilite.channel")
        .orElse(providers.environmentVariable("PUBLISHING_CHANNEL"))
        .orElse("snapshots")
        .map { channel ->
            require(channel == "snapshots" || channel == "releases") {
                "Invalid Reposilite channel '$channel': expected snapshots or releases"
            }
            channel
        }

    val reposiliteUrl = providers.gradleProperty("reposilite.url")
        .orElse(providers.environmentVariable("REPOSILITE_URL"))
        .orElse(reposiliteChannel.map { "https://repo.arial.su/$it" })

    val reposiliteUsername = providers.gradleProperty("reposilite.user")
        .orElse(providers.environmentVariable("REPOSILITE_USERNAME"))

    val reposiliteToken = providers.gradleProperty("reposilite.token")
        .orElse(providers.environmentVariable("REPOSILITE_TOKEN"))

    if (!pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform")) {
        extensions.configure<JavaPluginExtension> {
            withSourcesJar()
        }
    }

    extensions.configure<PublishingExtension> {
        if (!pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform")) {
            publications {
                create<MavenPublication>("maven") {
                    groupId = rootProject.group.toString()
                    artifactId = project.name
                    version = project.version.toString()

                    from(project.components.getByName("java"))
                }
            }
        }

        if (publishRemote) {
            repositories {
                maven {
                    name = "GitHubPackages"
                    url = uri("https://maven.pkg.github.com/${githubRepository.get()}")

                    credentials {
                        username = githubActor.orNull
                        password = githubToken.orNull
                    }
                }

                maven {
                    name = "Reposilite"
                    url = uri(reposiliteUrl.get())

                    credentials {
                        username = reposiliteUsername.orNull
                        password = reposiliteToken.orNull
                    }
                }
            }
        }
    }
}

private fun Project.isPublishingSkipped(): Boolean =
    findProperty("skipPublishing")?.toString()?.equals("true", ignoreCase = true) == true

private fun shortGitCommitHash(workingDir: File): String? {
    return try {
        val process = ProcessBuilder("git", "rev-parse", "--short=7", "HEAD")
            .directory(workingDir)
            .redirectOutput(ProcessBuilder.Redirect.PIPE)
            .redirectError(ProcessBuilder.Redirect.PIPE)
            .start()

        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return null
        }

        if (process.exitValue() != 0) {
            return null
        }

        process.inputStream.bufferedReader().readText().trim().takeIf { it.isNotEmpty() }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        null
    }
}
