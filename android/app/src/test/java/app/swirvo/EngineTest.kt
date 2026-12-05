package app.swirvo

import androidx.test.core.app.ApplicationProvider
import app.swirvo.core.Engine
import app.swirvo.core.EngineException
import app.swirvo.core.Library
import app.swirvo.core.Native
import app.swirvo.core.Runner
import app.swirvo.core.ToolId
import app.swirvo.core.ToolOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Every tool the app offers, run through the real Rust engine and the same JNI bridge the
 * phone uses (with the PC build of the library). This is what catches a wrong option name
 * or a renamed tool before a phone does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EngineTest {
    private lateinit var lib: Library

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<SwirvoApp>()
        assumeTrue("the PC build of the engine isn't there: cargo build -p swirvo-android", Native.loaded)
        lib = app.library
        lib.dir.listFiles()?.forEach { it.deleteRecursively() }
        lib.refresh()
    }

    private fun run(tool: ToolId, files: List<File>, o: ToolOptions = ToolOptions()) =
        runBlocking { Runner.run(lib, tool, files, o) }

    private fun pages(f: File): Int = runBlocking { Engine.pageCount(f) } ?: -1

    private fun textPdf(name: String, text: String): File {
        val src = File(lib.newWorkDir(), "$name.txt").apply { writeText(text) }
        val out = run(ToolId.DOCUMENTS, listOf(src)).files.single()
        assertEquals("pdf", out.extension)
        assertEquals(lib.dir.canonicalPath, out.parentFile!!.canonicalPath)
        return out
    }

    private fun png(name: String, w: Int, h: Int, clear: Boolean): File {
        val img = BufferedImage(w, h, if (clear) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        if (!clear) {
            g.color = Color.WHITE
            g.fillRect(0, 0, w, h)
        }
        g.color = Color(0x1A, 0x3D, 0x9C)
        g.stroke = BasicStroke(h / 12f)
        g.drawArc(w / 10, h / 5, w / 3, h / 2, 20, 300)
        g.drawLine(w / 2, h / 2, w * 9 / 10, h / 3)
        g.dispose()
        return File(lib.newWorkDir(), "$name.png").also { ImageIO.write(img, "png", it) }
    }

    @Test
    fun makeAndChangePdfs() {
        val a = textPdf("Alpha", "Alpha page\nSecond line")
        val b = textPdf("Beta", "Beta page")
        assertEquals(1, pages(a))

        val merged = run(ToolId.MERGE, listOf(a, b)).files.single()
        assertEquals(2, pages(merged))

        assertEquals(2, run(ToolId.SPLIT, listOf(merged)).files.size)
        val second = run(ToolId.SPLIT, listOf(merged), ToolOptions(pickPages = true, splitPages = "2")).files.single()
        assertEquals(1, pages(second))

        val turned = run(ToolId.ROTATE, listOf(merged), ToolOptions(turns = 2)).files.single()
        assertEquals(2, pages(turned))
        // Two quarter turns still read as one rotation in the name.
        assertEquals("Alpha (merged) (rotated).pdf", turned.name)

        val numbered = run(ToolId.NUMBERS, listOf(merged), ToolOptions(numberStyle = "n", numberSpot = "top-right")).files.single()
        assertEquals(2, pages(numbered))

        val stamped = run(
            ToolId.WATERMARK,
            listOf(merged),
            ToolOptions(watermarkText = "DRAFT", watermarkColor = "blue", watermarkStrength = "0.4"),
        ).files.single()
        assertEquals(2, pages(stamped))

        val small = run(ToolId.COMPRESS, listOf(merged), ToolOptions(quality = "smallest"))
        assertEquals(2, pages(small.files.single()))
        assertTrue(small.before > 0 && small.after > 0)

        // Nothing is left behind: outputs are in the library, work folders are gone.
        assertTrue(lib.dir.listFiles()!!.all { it.isFile && it.extension == "pdf" })
    }

    @Test
    fun passwords() {
        val a = textPdf("Contract", "Private")
        val locked = run(ToolId.PROTECT, listOf(a), ToolOptions(password = "s3cret")).files.single()
        try {
            run(ToolId.UNLOCK, listOf(locked), ToolOptions(password = "wrong"))
            fail("a wrong password unlocked the file")
        } catch (_: EngineException) {
        }
        val open = run(ToolId.UNLOCK, listOf(locked), ToolOptions(password = "s3cret")).files.single()
        assertEquals(1, pages(open))
    }

    @Test
    fun getContentOut() {
        val a = textPdf("Notes", "Swirvo reads this line")
        val text = run(ToolId.TEXT, listOf(a)).text!!
        assertTrue(text, text.contains("Swirvo reads this line"))

        val word = run(ToolId.WORD, listOf(a)).files.single()
        assertEquals("docx", word.extension)

        val b = textPdf("Two", "Second")
        val merged = run(ToolId.MERGE, listOf(a, b)).files.single()
        val jpgs = run(ToolId.PICTURES, listOf(merged)).files
        assertEquals(2, jpgs.size)
        assertTrue(jpgs.all { it.extension == "jpg" && it.length() > 0 })
        val pngs = run(ToolId.PICTURES, listOf(a), ToolOptions(png = true)).files
        assertTrue(pngs.single().extension == "png")
    }

    @Test
    fun photosAndSignature() {
        val photo = png("Receipt", 600, 800, clear = false)
        val pdf = run(ToolId.PHOTOS, listOf(photo)).files.single()
        assertEquals(1, pages(pdf))

        val doc = textPdf("Agreement", "Sign below")
        val sig = png("signature", 400, 160, clear = true)
        val signed = runBlocking { Runner.sign(lib, doc, sig, 1, 0.7f, 0.85f, 0.3f, "signed") }
        assertEquals("Agreement signed.pdf", signed.name)
        assertEquals(1, pages(signed))
    }

    @Test
    fun pageEditsInPlace() {
        val a = textPdf("Book", "One")
        val b = textPdf("More", "Two")
        runBlocking { Runner.append(lib, a, b) }
        assertEquals(2, pages(a))
        runBlocking { Runner.editPages(lib, a, "rotate", "2") }
        assertEquals(2, pages(a))
        runBlocking { Runner.editPages(lib, a, "delete", "1") }
        assertEquals(1, pages(a))
        assertEquals("Book.pdf", a.name)
    }
}
