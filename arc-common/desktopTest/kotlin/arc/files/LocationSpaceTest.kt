package arc.files

import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Paths
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LocationSpaceTest {

    @Test
    fun loadPackagedAsset() {
        val archive = Files.createTempFile("arc test ", ".jar")
        val thread = Thread.currentThread()
        val previous = thread.contextClassLoader

        try {
            JarOutputStream(Files.newOutputStream(archive)).use { output ->
                output.putNextEntry(JarEntry(ASSET))
                output.write(CONTENT.encodeToByteArray())
                output.closeEntry()
            }

            URLClassLoader(arrayOf(archive.toUri().toURL()), null).use { loader ->
                thread.contextClassLoader = loader

                val path = SimpleLocationSpace.classpath(ASSET)
                assertEquals(path, SimpleLocationSpace.classpath("/$ASSET"))
                assertEquals(CONTENT, Files.readString(Paths.get(path.toString())))
                assertFailsWith<IllegalArgumentException> { SimpleLocationSpace.classpath("missing.txt") }
            }
        } finally {
            thread.contextClassLoader = previous
            Files.deleteIfExists(archive)
        }
    }

    private companion object {

        const val ASSET = "shader pack/пример.json"
        const val CONTENT = "Arc engine"
    }
}
