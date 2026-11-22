package com.ajv009.bandaid

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps every hand-written Kotlin file under 300 lines (vendored concentus is excluded). */
class CodeSizeTest {
    @Test
    fun noKotlinFileExceeds300Lines() {
        val root = File("src/main")
        val tooLong = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && !it.path.contains("org/concentus") }
            .filter { it.readLines().size > 300 }
            .map { "${it.path}: ${it.readLines().size} lines" }
            .toList()
        assertTrue("Files over 300 lines: $tooLong", tooLong.isEmpty())
    }
}
