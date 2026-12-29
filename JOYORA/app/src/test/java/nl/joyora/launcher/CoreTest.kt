package nl.joyora.launcher

import nl.joyora.launcher.core.GameZip
import nl.joyora.launcher.core.MetaParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CoreTest {
    @Test fun leestOpenGraphEnIconen() {
        val html = """<html><head><title>Terugval</title>
            <!-- <meta property="og:title" content="fout"> -->
            <meta content="Super &amp; Spel" property='og:title'>
            <meta name="description" content="Leuk > spel">
            <meta property="og:image" content="/img/og.png">
            <link rel="icon" sizes="32x32" href="small.png">
            <link rel="apple-touch-icon" href="big.png">
            </head></html>"""
        val m = MetaParser.parse(html, "https://example.com/games/a/")
        assertEquals("Super & Spel", m.title)
        assertEquals("Leuk > spel", m.description)
        assertEquals("https://example.com/img/og.png", m.images.first())
        assertEquals("https://example.com/games/a/big.png", m.icons.first())
        assertEquals("https://example.com/favicon.ico", m.icons.last())
    }

    @Test fun zonderMetadataTeltDeTitel() {
        val m = MetaParser.parse("<title>\n Mijn   spel </title>", "https://example.com")
        assertEquals("Mijn spel", m.title)
        assertEquals("https://example.com/favicon.ico", m.icons.single())
    }

    @Test fun controleertLinks() {
        assertEquals("https://play2048.co", MetaParser.normalizeUrl(" play2048.co "))
        assertNull(MetaParser.normalizeUrl("geen link"))
        assertNull(MetaParser.normalizeUrl("javascript://alert.1"))
        assertNull(MetaParser.normalizeUrl("hallo"))
    }

    private fun zip(vararg names: String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            names.forEach { z.putNextEntry(ZipEntry(it)); z.write("x".toByteArray()); z.closeEntry() }
        }
        return out.toByteArray()
    }

    private fun tempDir() = File.createTempFile("joy", "").let { it.delete(); it.mkdirs(); it }

    @Test fun vindtStartbestandInZip() {
        val dir = tempDir()
        GameZip.extract(ByteArrayInputStream(zip("game/a.html", "game/index.html", "game/x/index.html")), dir)
        assertEquals("game/index.html", GameZip.findEntry(dir))
        dir.deleteRecursively()
    }

    @Test fun weigertPadenBuitenDeMap() {
        val dir = tempDir()
        var refused = false
        try {
            GameZip.extract(ByteArrayInputStream(zip("../kwaad.html")), dir)
        } catch (e: IOException) {
            refused = true
        }
        assertTrue(refused)
        dir.deleteRecursively()
    }
}
