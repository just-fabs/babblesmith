/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.dictionary

import dev.patrickgold.florisboard.ime.dictionary.LearnedWordWithdrawal.Decision
import dev.patrickgold.florisboard.ime.nlp.latin.WordLearningGate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * E8b, the database half of taking a count back: [LearnedWordsDao.withdrawWord] run against a DAO whose
 * queries are answered from a list in memory (no Room, no device). It checks what is *written*, which the
 * decision test ([LearnedWordWithdrawalTest]) cannot.
 */
class LearnedWordsDaoWithdrawTest {
    /** Only the queries `withdrawWord` uses do anything; every other query is not expected to be called. */
    private class MemoryDao(vararg rows: LearnedWordEntry) : LearnedWordsDao() {
        val words = rows.toMutableList()

        fun row(id: Long) = words.firstOrNull { it.id == id }

        override suspend fun findWordByKey(lang: String, key: String) = words.firstOrNull { it.lang == lang && it.key == key }
        override suspend fun setWordCount(id: Long, count: Int, now: Long) {
            val i = words.indexOfFirst { it.id == id }
            words[i] = words[i].copy(count = count, lastUsed = now)
        }
        override suspend fun setPromoted(id: Long, promoted: Boolean) {
            val i = words.indexOfFirst { it.id == id }
            words[i] = words[i].copy(promoted = promoted)
        }
        override suspend fun deleteWord(id: Long) {
            words.removeAll { it.id == id }
        }

        override suspend fun wordsFor(lang: String): List<LearnedWordEntry> = TODO()
        override fun allAsFlow(): Flow<List<LearnedWordEntry>> = flowOf(words)
        override suspend fun allWords(): List<LearnedWordEntry> = TODO()
        override suspend fun findWord(lang: String, word: String): LearnedWordEntry? = TODO()
        override suspend fun retitleWord(id: Long, word: String) = TODO()
        override suspend fun insertWord(entry: LearnedWordEntry): Long = TODO()
        override suspend fun bumpWord(id: Long, weight: Int, now: Long) = TODO()
        override suspend fun deleteAllWords() = TODO()
        override suspend fun deleteUnpromotedWords() = TODO()
        override suspend fun deleteWords(lang: String, ids: List<Long>) = TODO()
        override suspend fun bigramsFor(lang: String): List<LearnedBigramEntry> = TODO()
        override suspend fun allBigrams(): List<LearnedBigramEntry> = TODO()
        override suspend fun findBigram(lang: String, prev: String, word: String): LearnedBigramEntry? = TODO()
        override suspend fun insertBigram(entry: LearnedBigramEntry): Long = TODO()
        override suspend fun bumpBigram(id: Long, now: Long) = TODO()
        override suspend fun deleteBigram(id: Long) = TODO()
        override suspend fun deleteAllBigrams() = TODO()
        override suspend fun updateWords(entries: List<LearnedWordEntry>) = TODO()
        override suspend fun updateBigrams(entries: List<LearnedBigramEntry>) = TODO()
        override suspend fun deleteWordsById(ids: List<Long>) = TODO()
        override suspend fun deleteBigramsById(ids: List<Long>) = TODO()
    }

    private val w = WordLearningGate.REJECTION_WEIGHT

    private fun entry(id: Long, key: String, count: Int, promoted: Boolean = false, lastUsed: Long = 100L) =
        LearnedWordEntry(id = id, word = key, key = key, lang = "de", count = count, lastUsed = lastUsed, promoted = promoted)

    @Test
    fun `three becomes one`() = runBlocking {
        val dao = MemoryDao(entry(1, "yoko", 3))
        val decision = dao.withdrawWord("de", "yoko", w, promotedByThisCount = false)
        assertEquals(Decision.Lower(3 - w, unpromote = false), decision)
        assertEquals(3 - w, dao.row(1)!!.count)
    }

    @Test
    fun `two removes the row`() = runBlocking {
        val dao = MemoryDao(entry(1, "yoko", 2), entry(2, "other", 5))
        assertEquals(Decision.Delete(unpromote = false), dao.withdrawWord("de", "yoko", w, promotedByThisCount = false))
        assertNull(dao.row(1))
        assertEquals(5, dao.row(2)!!.count, "another row is not touched")
    }

    @Test
    fun `a promotion this count caused goes back`() = runBlocking {
        val dao = MemoryDao(entry(1, "yoko", 3, promoted = true))
        val decision = dao.withdrawWord("de", "yoko", w, promotedByThisCount = true)
        assertEquals(Decision.Lower(3 - w, unpromote = true), decision)
        assertFalse(dao.row(1)!!.promoted)
        assertEquals(3 - w, dao.row(1)!!.count)
    }

    @Test
    fun `a promotion this count did not cause stays untouched`() = runBlocking {
        val dao = MemoryDao(entry(1, "yoko", 5, promoted = true))
        assertEquals(Decision.Nothing, dao.withdrawWord("de", "yoko", w, promotedByThisCount = false))
        assertTrue(dao.row(1)!!.promoted)
        assertEquals(5, dao.row(1)!!.count)
    }

    @Test
    fun `a missing row or another language is left alone`() = runBlocking {
        val dao = MemoryDao(entry(1, "yoko", 3))
        assertEquals(Decision.Nothing, dao.withdrawWord("de", "nope", w, promotedByThisCount = false))
        assertEquals(Decision.Nothing, dao.withdrawWord("en", "yoko", w, promotedByThisCount = false))
        assertEquals(3, dao.row(1)!!.count)
    }
}
