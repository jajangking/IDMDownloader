package com.idm.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {

    @Test
    fun extractUrl_mengambilUrlPertamaDariTeks() {
        assertEquals(
            "https://contoh.com/file.zip",
            UrlUtils.extractUrl("Cek https://contoh.com/file.zip sekarang")
        )
        assertEquals("http://a.test/x", UrlUtils.extractUrl("http://a.test/x"))
        assertNull(UrlUtils.extractUrl("tidak ada tautan"))
    }

    @Test
    fun normalize_menambahkanHttpsJikaSkemaTidakAda() {
        assertEquals("https://contoh.com/file", UrlUtils.normalize("contoh.com/file"))
        assertEquals("http://contoh.com/file", UrlUtils.normalize("http://contoh.com/file"))
    }

    @Test
    fun isValidUrl_menolakInputKosongDanSkemaLain() {
        assertTrue(UrlUtils.isValidUrl("https://contoh.com/file.zip"))
        assertTrue(UrlUtils.isValidUrl("contoh.com/file.zip"))
        assertFalse(UrlUtils.isValidUrl(""))
        assertFalse(UrlUtils.isValidUrl("https://"))
        assertFalse(UrlUtils.isValidUrl("ftp://contoh.com/file"))
    }

    @Test
    fun isHttp_hanyaMengenaliHttp() {
        assertTrue(UrlUtils.isHttp("http://contoh.com/a"))
        assertFalse(UrlUtils.isHttp("https://contoh.com/a"))
    }

    @Test
    fun sanitize_menghapusKarakterBerbahaya() {
        val result = UrlUtils.sanitize("../folder/nama?file.zip")
        assertFalse(result.contains('/'))
        assertFalse(result.contains('\\'))
        assertFalse(result.contains('?'))
        assertTrue(result.isNotBlank())
    }

    @Test
    fun nameFromDisposition_membacaNamaFile() {
        assertEquals("laporan.pdf", UrlUtils.nameFromDisposition("attachment; filename=\"laporan.pdf\""))
        assertEquals("laporan.pdf", UrlUtils.nameFromDisposition("attachment; filename*=UTF-8''laporan.pdf"))
        assertNull(UrlUtils.nameFromDisposition(null))
    }
}
