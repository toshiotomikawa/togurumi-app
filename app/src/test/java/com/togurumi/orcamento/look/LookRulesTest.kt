package com.togurumi.orcamento.look

import com.togurumi.orcamento.ui.theme.Corner
import com.togurumi.orcamento.ui.theme.Motion
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Size
import com.togurumi.orcamento.ui.theme.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Keeps the look in one place. These read the app's own source files, so a new screen that writes a raw
 * colour, a dp value off the 8 dp grid, a font size or an animation timing of its own fails the build.
 */
class LookRulesTest {
    private val main = File("src/main").also { require(it.isDirectory) { "Run from the app module: ${it.absolutePath}" } }
    private val theme = File(main, "java/com/togurumi/orcamento/ui/theme/Theme.kt")
    private val kotlin = main.walk().filter { it.extension == "kt" }.toList()
    private val outsideTheme = kotlin.filter { it.canonicalPath != theme.canonicalPath }

    /** Each hit as "file:line: text", with comments stripped so prose like "48 dp" does not count. */
    private fun hits(files: List<File>, pattern: Regex): List<String> = files.flatMap { file ->
        file.readLines().mapIndexedNotNull { i, raw ->
            val line = raw.substringBefore("//").let { if (it.trimStart().startsWith("*")) "" else it }
            if (pattern.containsMatchIn(line)) "${file.name}:${i + 1}: ${raw.trim()}" else null
        }
    }

    @Test
    fun `the Kotlin sources are found`() {
        assertTrue(theme.isFile)
        assertTrue(outsideTheme.size >= 5)
    }

    @Test
    fun `every spacing, size and corner token is a multiple of 8 dp`() {
        (Space.all + Size.all + Corner.all).forEach { dp ->
            assertEquals("$dp is off the 8 dp grid", 0f, dp.value % 8f)
            assertTrue("$dp must be above zero", dp.value > 0f)
        }
    }

    @Test
    fun `no dp value is written outside the theme file`() {
        assertEquals(emptyList<String>(), hits(outsideTheme, Regex("""\b\d+(\.\d+)?f?\s*\.dp\b|\bDp\s*\(""")))
    }

    @Test
    fun `every dp value in the theme file is a multiple of 8`() {
        val values = Regex("""\b(\d+(\.\d+)?)\.dp\b""").findAll(theme.readText().lines().joinToString("\n") { it.substringBefore("//") })
            .map { it.groupValues[1].toFloat() }.toList()
        assertTrue(values.isNotEmpty())
        values.forEach { assertEquals("$it dp is off the 8 dp grid", 0f, it % 8f) }
    }

    @Test
    fun `no colour is written outside the theme file`() {
        val colour = Regex("""\bColor\s*\(|\bColor\.(Black|White|Red|Green|Blue|Gray|Grey|Yellow|Cyan|Magenta|Transparent|LightGray|DarkGray)\b|0x[0-9A-Fa-f]{6,8}\b|"#[0-9A-Fa-f]{3,8}"|\bColor\.valueOf|\bparseColor\b""")
        assertEquals(emptyList<String>(), hits(outsideTheme, colour))
    }

    @Test
    fun `resources hold colours only in colors xml, and those are the palette's`() {
        val res = File(main, "res")
        val colorsXml = File(res, "values/colors.xml")
        val hex = Regex("""#[0-9A-Fa-f]{6,8}\b""")
        val stray = res.walk().filter { it.isFile && it.extension == "xml" && it != colorsXml }
            .flatMap { f -> hex.findAll(f.readText()).map { "${f.name}: ${it.value}" } }.toList()
        assertEquals(emptyList<String>(), stray)
        val palette = Palette.all.map { "%06X".format(it.value.toLong().ushr(32).toInt() and 0xFFFFFF) }.toSet()
        hex.findAll(colorsXml.readText()).forEach {
            assertTrue("${it.value} in colors.xml is not a palette colour", it.value.drop(1).takeLast(6).uppercase() in palette)
        }
    }

    @Test
    fun `font sizes and animation timings are written only in the theme file`() {
        assertEquals(emptyList<String>(), hits(outsideTheme, Regex("""\b\d+(\.\d+)?\.sp\b|\btween\s*\(|\bspring\s*\(|\bkeyframes\s*\(|Easing\s*\(|\bdurationMillis\b""")))
    }

    @Test
    fun `the motion set is short and turns off with the phone's setting`() {
        assertTrue(Motion.QUICK_MS in 100..200 && Motion.STANDARD_MS in 200..320)
        assertTrue(Motion.reducedFrom(0f, 1f))
        assertTrue(Motion.reducedFrom(1f, 0f))
        assertTrue(!Motion.reducedFrom(1f, 1f))
        val off = Motion(reduced = true)
        assertEquals(1f, off.pressedScale)
        assertEquals(1f, off.popScale)
        assertEquals(null, off.placement())
    }

    @Test
    fun `every icon and image says what it is, or says why it is decorative`() {
        // An Icon( or Image( call either names a description or sits under a "// decorative:" note giving the reason.
        val problems = kotlin.flatMap { file ->
            val lines = file.readLines()
            lines.indices.filter { Regex("""(^|[^.\w])(Icon|Image)\s*\(""").containsMatchIn(lines[it].substringBefore("//")) }
                .mapNotNull { i ->
                    val call = lines.subList(i, minOf(i + 6, lines.size)).joinToString(" ")
                    val described = Regex("""contentDescription\s*=\s*(?!null)""").containsMatchIn(call) ||
                        Regex("""(Icon|Image)\s*\([^,]+,\s*"[^"]+"""").containsMatchIn(call)
                    val decorative = (maxOf(0, i - 3)..i).any { lines[it].contains("// decorative:") }
                    val parameter = Regex("""contentDescription\s*=\s*(description|artDescription|label)\b""").containsMatchIn(call)
                    if (described || decorative || parameter) null else "${file.name}:${i + 1}: ${lines[i].trim()}"
                }
        }
        assertEquals(emptyList<String>(), problems)
    }
}
