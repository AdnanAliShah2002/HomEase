package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomEaseBrandKitTest {

    @Test
    fun `brand geometry uses exact 240x240 mark and 7 outlined wordmark glyphs`() {
        assertEquals(240f, HomEaseBrandGeometry.MARK_VIEWBOX_SIZE, 0.001f)
        assertEquals(7, HomEaseBrandGeometry.wordmarkGlyphs.size)
        assertEquals(830L, HomEaseBrandGeometry.MOTION_DURATION_MS)
        assertEquals(216f / 33.143f, HomEaseBrandGeometry.WORDMARK_ASPECT_RATIO, 0.0001f)
    }

    @Test
    fun `svg tokenizer parses negative numbers and compact path commands deterministically`() {
        val tokens = SvgPathParser.tokenize(HomEaseBrandGeometry.ROOF_PATH_STRING)
        assertTrue(tokens.isNotEmpty())
        assertEquals("M", tokens.first())
        assertEquals("Z", tokens.last())

        val glyphTokens = SvgPathParser.tokenize(HomEaseBrandGeometry.wordmarkGlyphs[1].d)
        assertTrue("Expected negative coordinate token -8 in 'o' glyph", glyphTokens.contains("-8"))
        assertFalse(glyphTokens.any { it.isBlank() })
    }

    @Test
    fun `staged 830ms motion timeline matches Brand Kit keyframes`() {
        val start = HomEaseBrandGeometry.motionSnapshotAt(0L, reduceMotion = false)
        assertEquals(0f, start.outlineTrim, 0.001f)
        assertEquals(0f, start.seamTrim, 0.001f)
        assertEquals(0f, start.fillAlpha, 0.001f)
        assertEquals(1f, start.traceAlpha, 0.001f)
        assertEquals(0f, start.wordAlpha, 0.001f)
        assertEquals(6f, start.wordOffsetDp, 0.001f)

        val mid = HomEaseBrandGeometry.motionSnapshotAt(450L, reduceMotion = false)
        assertEquals(1f, mid.outlineTrim, 0.001f)
        assertTrue(mid.seamTrim in 0.85f..0.95f)
        assertTrue(mid.fillAlpha > 0f && mid.fillAlpha < 1f)
        assertEquals(1f, mid.traceAlpha, 0.001f)
        assertEquals(0f, mid.wordAlpha, 0.001f)

        val end = HomEaseBrandGeometry.motionSnapshotAt(830L, reduceMotion = false)
        assertEquals(1f, end.outlineTrim, 0.001f)
        assertEquals(1f, end.seamTrim, 0.001f)
        assertEquals(1f, end.fillAlpha, 0.001f)
        assertEquals(0f, end.traceAlpha, 0.001f)
        assertEquals(1f, end.wordAlpha, 0.001f)
        assertEquals(0f, end.wordOffsetDp, 0.001f)
    }

    @Test
    fun `reduced motion renders completed brand lockup immediately`() {
        val snap = HomEaseBrandGeometry.motionSnapshotAt(0L, reduceMotion = true)
        assertEquals(1f, snap.outlineTrim, 0.001f)
        assertEquals(1f, snap.seamTrim, 0.001f)
        assertEquals(1f, snap.fillAlpha, 0.001f)
        assertEquals(0f, snap.traceAlpha, 0.001f)
        assertEquals(1f, snap.wordAlpha, 0.001f)
        assertEquals(0f, snap.wordOffsetDp, 0.001f)
    }
}
