/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.math.hypot
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** [PersonalTouch]: when it learns, what it keeps in its file, and that switching it off leaves nothing. */
class PersonalTouchTest {

    private val layout = GermanEvalKeyboard.layout
    private val dir = createTempDirectory("personal-touch").toFile()
    private val file = File(dir, "touch_offsets.txt")
    private val temp = File(dir, "touch_offsets.txt.tmp")
    private var on = true

    /** A process start: nothing in memory, only what is on disk. */
    private fun start() = PersonalTouch(dir) { on }

    private fun PersonalTouch.type(word: String, times: Int = 1, isKnownWord: Boolean = true) = repeat(times) {
        val taps = GermanEvalKeyboard.tapsFor(word)
        for (i in taps.indices step 2) taps[i] += 0.3f
        learn(layout, word, taps, isKnownWord)
    }

    private fun PersonalTouch.shiftOf(ch: Char): Float {
        val index = layout.indexOf(ch)
        return layoutFor(layout).xAt(index) - layout.xAt(index)
    }

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun `the file is written with the 25th word and read at the next start`() {
        val touch = start()
        touch.type("haus", times = 24)
        assertFalse(file.exists(), "24 words")
        touch.type("haus")
        assertTrue(file.isFile, "25 words")
        assertFalse(temp.exists())
        assertTrue(touch.shiftOf('h') > 0.1f)
        assertEquals(touch.shiftOf('h'), start().shiftOf('h'))
    }

    @Test
    fun `the file holds a count and a position per key, and no word`() {
        start().type("haus", times = 25)
        val (signature, entries) = file.readText().split('\t')
        assertEquals(layout.signature(), signature)
        assertEquals("ahsu".map { "${it.code}:25" }, entries.split(';').map { it.split(':').take(2).joinToString(":") })
        assertTrue(entries.split(';').all { it.split(':').size == 4 })
    }

    @Test
    fun `clearing deletes both files and what is in memory`() {
        val touch = start()
        touch.type("haus", times = 25)
        temp.writeText("left behind by a process that died while writing")
        touch.clear()
        assertEquals(emptyList(), dir.list()!!.toList())
        assertSame(layout, touch.layoutFor(layout))
        assertSame(layout, start().layoutFor(layout))
    }

    @Test
    fun `clearing works in a process that has not read the file`() {
        start().type("haus", times = 25)
        val touch = start()
        touch.clear()
        assertFalse(file.exists())
        assertSame(layout, touch.layoutFor(layout))
    }

    @Test
    fun `a word that was on its way when the setting was switched off leaves nothing`() {
        val touch = start()
        touch.type("haus", times = 25)
        on = false
        touch.clear()
        touch.type("haus", times = 25)
        assertEquals(emptyList(), dir.list()!!.toList())
        on = true
        assertSame(layout, touch.layoutFor(layout), "switched on again, it starts from nothing")
    }

    @Test
    fun `switched off, the keys are read as drawn`() {
        val touch = start()
        touch.type("haus", times = 25)
        on = false
        assertSame(layout, touch.layoutFor(layout))
    }

    @Test
    fun `a word the dictionary does not know teaches nothing`() {
        val touch = start()
        touch.type("haus", times = 25, isKnownWord = false)
        assertSame(layout, touch.layoutFor(layout))
        assertFalse(file.exists())
    }

    @Test
    fun `only a typed word outside incognito may teach anything`() {
        assertTrue(PersonalTouch.mayLearn(wasTyped = true, isIncognito = false))
        assertFalse(PersonalTouch.mayLearn(wasTyped = true, isIncognito = true))
        assertFalse(PersonalTouch.mayLearn(wasTyped = false, isIncognito = false))
        assertFalse(PersonalTouch.mayLearn(wasTyped = false, isIncognito = true))
    }

    @Test
    fun `a damaged file never throws and never moves a key too far`() {
        val signature = layout.signature()
        val h = 'h'.code
        val damaged = listOf(
            "", "\t", "no tab at all", "other-1-1\t$h:5:0.1:0.1", "$signature\t", "$signature\t$h:5:0.1",
            "$signature\t$h:x:y:z;$h:0:0.1:0.1;$h:999:0.1:0.1;$h:5:NaN:0;$h:5:1e39:0;$h:5:9:0",
            "\u0000\u0001\uFFFD;:\t:;\n\t\n",
        )
        for (text in damaged) {
            file.writeText(text)
            assertSame(layout, start().layoutFor(layout), text)
        }
        file.writeText("garbage\n$signature\t$h:200:1.0:1.0;$h")
        val moved = start().layoutFor(layout)
        val index = layout.indexOf('h')
        val shift = hypot(moved.xAt(index) - layout.xAt(index), moved.yAt(index) - layout.yAt(index))
        assertTrue(shift > 0f && shift <= TouchOffsets.MAX_SHIFT + 1e-4f, "the sound line is read, within the limit: $shift")

        file.delete()
        file.mkdir()
        val touch = start()
        assertSame(layout, touch.layoutFor(layout), "a folder in place of the file")
        touch.type("haus", times = 25)
        assertTrue(touch.shiftOf('h') > 0f, "learning goes on in memory")
    }
}
