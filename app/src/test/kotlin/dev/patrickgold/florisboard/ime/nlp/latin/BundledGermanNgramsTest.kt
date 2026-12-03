/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * fabs-pad (Entscheidung 03.12.2026): the German word-pair and word-triple tables ship in the APK, so
 * next-word prediction works without a download. Both catalogs must call "de" bundled (which keeps the
 * download and the delete path away from it) and the shipped files must be readable by [NgramIndex].
 */
class BundledGermanNgramsTest {

    private fun asset(name: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            File(dir, "app/src/main/assets/ime/dict/$name").takeIf { it.isFile }?.let { return it }
            File(dir, "src/main/assets/ime/dict/$name").takeIf { it.isFile }?.let { return it }
            dir = dir.parentFile
        }
        error("could not locate ime/dict/$name")
    }

    @Test
    fun `de is bundled in both catalogs`() {
        assertTrue("de" in BigramCatalog.BUNDLED)
        assertTrue("de" in TrigramCatalog.BUNDLED)
    }

    @Test
    fun `a bundled language has no download entry`() {
        assertNull(BigramCatalog.forLang("de"), "a download entry would fetch the file a second time")
        assertNull(TrigramCatalog.forLang("de"), "a download entry would fetch the file a second time")
    }

    @Test
    fun `no bundled language is also offered for download`() {
        assertTrue(BigramCatalog.all.none { it.lang in BigramCatalog.BUNDLED })
        assertTrue(TrigramCatalog.all.none { it.lang in TrigramCatalog.BUNDLED })
    }

    @Test
    fun `every bundled language has its asset file`() {
        BigramCatalog.BUNDLED.forEach { assertTrue(asset("${it}_bigrams.txt").length() > 0, "${it}_bigrams.txt") }
        TrigramCatalog.BUNDLED.forEach { assertTrue(asset("${it}_trigrams.txt").length() > 0, "${it}_trigrams.txt") }
    }

    @Test
    fun `the bundled german pair table predicts after a common word`() {
        val index = NgramIndex.parse(asset("de_bigrams.txt").readText())
        assertEquals(150_000, index.size)
        assertTrue(index.countOf("in der") > 0)
        assertTrue(index.topContinuations("in", 3).isNotEmpty())
    }

    @Test
    fun `the bundled german triple table predicts after two common words`() {
        val index = NgramIndex.parse(asset("de_trigrams.txt").readText())
        assertEquals(100_000, index.size)
        assertTrue(index.topContinuations("in der", 3).isNotEmpty())
    }
}
