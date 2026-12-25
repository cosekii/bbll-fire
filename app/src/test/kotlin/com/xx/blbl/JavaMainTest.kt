package com.xx.blbl

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Runs the frozen Java tests, which are programs with a `main`. */
@RunWith(Parameterized::class)
class JavaMainTest(private val name: String) {
    @Test
    fun passes() {
        // Each in its own process, because one of them ends with System.exit.
        val java = File(System.getProperty("java.home"), "bin/java").path
        val classes = System.getProperty("java.class.path")
        val command = listOf(java, "-ea", "-cp", classes, name)
        val test = ProcessBuilder(command).redirectErrorStream(true).start()
        val output = test.inputStream.bufferedReader().readText()
        assertEquals(output, 0, test.waitFor())
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun names(): List<String> = listOf("src/test/java", "../network/src/replaced/test")
            .map(::File)
            .flatMap { root ->
                root.walk()
                    .filter { it.name.endsWith("Test.java") }
                    .map { it.relativeTo(root).path.removeSuffix(".java").replace('/', '.') }
                    .toList()
            }
            // Those of network are compiled only for the Java version.
            .filter {
                JavaMainTest::class.java.getResource("/${it.replace('.', '/')}.class") != null
            }
            .sorted()
    }
}
