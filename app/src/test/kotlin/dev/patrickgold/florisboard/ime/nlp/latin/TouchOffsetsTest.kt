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

import java.util.Random as JavaRandom
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [TouchOffsets]: what it learns from a word's taps, and what that is worth to the autocorrect.
 *
 * The second half types German the way a hand does that does not hit the middle of the keys — every key
 * has a spot this typist's finger goes to, and each tap scatters around that spot — and reads the result
 * with `suggest()`'s decision ([GermanEvalDecision.decide]), once against the keys as drawn and once
 * against the keys as this typist's taps have shown them to be.
 */
class TouchOffsetsTest {

    private val layout = GermanEvalKeyboard.layout

    private fun tapsAt(word: String, dx: Float, dy: Float): FloatArray =
        GermanEvalKeyboard.tapsFor(word).also { for (i in it.indices) it[i] += if (i % 2 == 0) dx else dy }

    @Test
    fun `a key without taps is left where it is`() {
        val offsets = TouchOffsets()
        assertNull(offsets.offsetOf('e'.code))
        assertTrue(offsets.applyTo(layout) === layout)
    }

    @Test
    fun `taps to one side move the key that way, less than measured while they are few`() {
        val offsets = TouchOffsets()
        offsets.learn(layout, "ee", tapsAt("ee", 0.3f, -0.1f))
        val few = offsets.offsetOf('e'.code)!!
        assertTrue(few[0] > 0f && few[0] < 0.1f, "two taps: ${few[0]}")
        repeat(60) { offsets.learn(layout, "ee", tapsAt("ee", 0.3f, -0.1f)) }
        val many = offsets.offsetOf('e'.code)!!
        assertTrue(abs(many[0] - 0.3f) < 0.04f && abs(many[1] + 0.1f) < 0.02f, "122 taps: ${many.toList()}")
        assertNull(offsets.offsetOf('r'.code), "only the key that was tapped")
    }

    @Test
    fun `a key follows a hand that changes`() {
        val offsets = TouchOffsets()
        repeat(TouchOffsets.WINDOW * 2) { offsets.learn(layout, "e", tapsAt("e", 0.3f, 0f)) }
        assertEquals(TouchOffsets.WINDOW, offsets.samples('e'.code))
        repeat(TouchOffsets.WINDOW) { offsets.learn(layout, "e", tapsAt("e", -0.3f, 0f)) }
        val x = offsets.offsetOf('e'.code)!![0]
        assertTrue(x < 0f, "twice as many taps to the right before, but the last ones were to the left: $x")
    }

    @Test
    fun `a key is never moved further than the limit`() {
        val offsets = TouchOffsets()
        repeat(200) { offsets.learn(layout, "e", tapsAt("e", 0.7f, 0.6f)) }
        val o = offsets.offsetOf('e'.code)!!
        assertTrue(o[0] * o[0] + o[1] * o[1] <= TouchOffsets.MAX_SHIFT * TouchOffsets.MAX_SHIFT + 1e-4f)
    }

    @Test
    fun `a tap further away than a key reaches, a long-press letter and a wrong tap count are not counted`() {
        val offsets = TouchOffsets()
        assertFalse(offsets.learn(layout, "e", tapsAt("e", 1.2f, 0f)))
        assertFalse(offsets.learn(layout, "e", floatArrayOf(Float.NaN, Float.NaN)))
        assertFalse(offsets.learn(layout, "ee", tapsAt("e", 0.1f, 0f)))
        assertFalse(offsets.learn(layout, "é", floatArrayOf(2f, 0f)), "no key for it")
        assertTrue(offsets.isEmpty)
    }

    @Test
    fun `a capital counts for its key`() {
        val offsets = TouchOffsets()
        offsets.learn(layout, "E", tapsAt("e", 0.2f, 0f))
        assertEquals(1, offsets.samples('e'.code))
    }

    @Test
    fun `what was written is read back, and what is not an entry is left out`() {
        val offsets = TouchOffsets()
        repeat(5) { offsets.learn(layout, "haus", tapsAt("haus", 0.2f, 0.1f)) }
        val back = TouchOffsets.decode(offsets.encode())
        for (ch in "haus") {
            assertEquals(offsets.samples(ch.code), back.samples(ch.code))
            assertEquals(offsets.offsetOf(ch.code)!!.toList(), back.offsetOf(ch.code)!!.toList())
        }
        val damaged = TouchOffsets.decode("101:5:0.1:0.1;x:1:0:0;102:0:0:0;103:5:NaN:0;104:5:9:0;;105:5:0.1")
        assertEquals(5, damaged.samples(101))
        for (code in 102..105) assertEquals(0, damaged.samples(code))
    }

    @Test
    fun `two arrangements of the same keys have different names`() {
        val flat = KeyProximityInfo.Layout(
            intArrayOf('q'.code, 'a'.code, 'y'.code), floatArrayOf(0f, 0f, 1.5f), floatArrayOf(0f, 0.5f, 1.0f),
        )
        val tall = KeyProximityInfo.Layout(
            intArrayOf('q'.code, 'a'.code, 'y'.code), floatArrayOf(0f, 0f, 1.5f), floatArrayOf(0f, 1.4f, 2.8f),
        )
        assertTrue(flat.signature() != tall.signature())
        assertEquals(tall.signature(), tall.shifted { floatArrayOf(0.1f, 0.1f) }.let { tall.signature() })
    }

    // ── What it is worth ─────────────────────────────────────────────────────────────────────────────────

    /**
     * A hand: where its finger goes for each key, and how much a tap scatters around that. Two typists that
     * differ only in [seed] are the same hand on two occasions: the same habit, other taps.
     */
    private class Typist(seed: Long, commonX: Float, commonY: Float, perKey: Float, val sigma: Float) {
        private val noise = JavaRandom(seed)
        private val habits = JavaRandom(HABIT_SEED)
        val habit: Map<Char, Pair<Float, Float>> = GermanEvalKeyboard.centres.keys.sorted().associateWith {
            (commonX + (habits.nextFloat() * 2 - 1) * perKey) to (commonY + (habits.nextFloat() * 2 - 1) * perKey)
        }

        /** The taps for [word] and what the keyboard takes them for: the nearest key each. */
        fun type(word: String): GermanEvalKeyboard.Typing {
            val low = word.lowercase()
            val taps = FloatArray(low.length * 2)
            val typed = StringBuilder()
            low.forEachIndexed { i, ch ->
                val (cx, cy) = GermanEvalKeyboard.centres.getValue(ch)
                val (hx, hy) = habit.getValue(ch)
                val x = cx + hx + noise.nextGaussian().toFloat() * sigma
                val y = cy + hy + noise.nextGaussian().toFloat() * sigma
                taps[i * 2] = x
                taps[i * 2 + 1] = y
                typed.append(GermanEvalKeyboard.centres.minByOrNull { (_, p) ->
                    (p.first - x) * (p.first - x) + (p.second - y) * (p.second - y)
                }!!.key)
            }
            return GermanEvalKeyboard.Typing(typed.toString(), taps)
        }
    }

    private class Outcome(val right: Int, val wrongWord: Int, val n: Int) {
        val rightPct get() = right * 100.0 / n
        val wrongPct get() = wrongWord * 100.0 / n
    }

    /** What stands in the text after Space for [words] typed by [typist], read against [against]. */
    private fun outcome(
        words: List<String>, typist: Typist, dict: GermanEvalDict, against: KeyProximityInfo.Layout,
    ): Outcome {
        var right = 0
        var wrongWord = 0
        for (word in words) {
            val typing = typist.type(word)
            val pending = GermanEvalDecision.decide(typing.typed, typing.taps, dict, layout = against)
            val result = pending.committed(AutoCorrectStrength.BALANCED) ?: typing.typed
            when {
                result.equals(word, ignoreCase = true) -> right++
                dict.freq.containsKey(result.lowercase()) -> wrongWord++
            }
        }
        return Outcome(right, wrongWord, words.size)
    }

    /** As the keyboard learns: from the words that came out as words, nothing else. */
    private fun learned(words: List<String>, typist: Typist, dict: GermanEvalDict): TouchOffsets {
        val offsets = TouchOffsets()
        for (word in words) {
            val typing = typist.type(word)
            if (dict.freq.containsKey(typing.typed)) offsets.learn(layout, typing.typed, typing.taps)
        }
        return offsets
    }

    @Test
    fun measureWhatTheLearnedOffsetsAreWorth() {
        val entries = EvalKeyboard.readDict("de.json")
        val dict = GermanEvalDict(entries)
        val pool = entries.keys.filter { GermanEvalKeyboard.typeable(it) }
        val weights = pool.map { exp(8.0 * (entries.getValue(it) - 128) / 127.0) }
        val total = weights.sum()
        val rng = Random(20261223)
        fun draw(): String {
            var x = rng.nextDouble() * total
            for (i in pool.indices) {
                x -= weights[i]
                if (x <= 0) return pool[i]
            }
            return pool.last()
        }
        val training = List(TRAINING_WORDS) { draw() }
        val test = List(TEST_WORDS) { draw() }

        println()
        println("=== Persönliches Tippmodell: $TEST_WORDS Wörter nach Häufigkeit, Stufe BALANCED, gelernt aus $TRAINING_WORDS Wörtern ===")
        println("| Hand | Tasten wie gezeichnet: richtig | falsches Wort | Tasten wie gelernt: richtig | falsches Wort |")
        println("|---|---|---|---|---|")
        val rows = LinkedHashMap<String, Pair<Outcome, Outcome>>()
        for ((name, make) in listOf<Pair<String, (Long) -> Typist>>(
            "trifft die Mitte, Streuung 0,20" to { s -> Typist(s, 0f, 0f, 0f, 0.20f) },
            "0,15 rechts und 0,10 tief, je Taste ±0,08, Streuung 0,20" to { s -> Typist(s, 0.15f, 0.10f, 0.08f, 0.20f) },
            "0,25 rechts und 0,15 tief, je Taste ±0,10, Streuung 0,20" to { s -> Typist(s, 0.25f, 0.15f, 0.10f, 0.20f) },
            "0,20 links und 0,20 hoch, je Taste ±0,10, Streuung 0,25" to { s -> Typist(s, -0.20f, -0.20f, 0.10f, 0.25f) },
        )) {
            val offsets = learned(training, make(1), dict)
            // The same hand and the same taps for both readings: only what they are measured against differs.
            val drawn = outcome(test, make(2), dict, layout)
            val personal = outcome(test, make(2), dict, offsets.applyTo(layout))
            rows[name] = drawn to personal
            println(
                "| $name | %.1f %% | %.1f %% | %.1f %% | %.1f %% |".format(
                    drawn.rightPct, drawn.wrongPct, personal.rightPct, personal.wrongPct,
                ),
            )
        }

        // The other side of it: the keys as learned from one hand, read for another. The model is kept per
        // arrangement of keys, not per hand, so this is what a change of thumb gets until it has caught up —
        // or until the setting is switched off and on. Printed, not limited: a known price, not a rule.
        fun rightThumb(seed: Long) = Typist(seed, 0.25f, 0.15f, 0.10f, 0.20f)
        fun leftThumb(seed: Long) = Typist(seed, -0.25f, 0.15f, 0.10f, 0.20f)
        val longTraining = List(LONG_TRAINING_WORDS) { draw() }
        val leftDrawn = outcome(test, leftThumb(2), dict, layout)
        for (words in listOf(training, longTraining)) {
            val other = outcome(test, leftThumb(2), dict, learned(words, rightThumb(1), dict).applyTo(layout))
            println(
                "| andere Hand: gelernt 0,25 rechts aus ${words.size} Wörtern, getippt 0,25 links | %.1f %% | %.1f %% | %.1f %% | %.1f %% | Verlust %.1f Punkte".format(
                    leftDrawn.rightPct, leftDrawn.wrongPct, other.rightPct, other.wrongPct,
                    leftDrawn.rightPct - other.rightPct,
                ),
            )
        }

        val (centredDrawn, centredPersonal) = rows.values.first()
        assertTrue(
            abs(centredPersonal.rightPct - centredDrawn.rightPct) < 1.0,
            "a hand that hits the middle must lose nothing: ${centredDrawn.rightPct} → ${centredPersonal.rightPct}",
        )
        // What the table says, held loosely: the keys as learned do not read the hand they were
        // learned from worse than the keys as drawn, and a hand that is well off the middle is read better.
        // The gain is small — a word or two in a hundred — because the decoder weighs a tap against the keys
        // around it, and a hand that is off by the same amount everywhere moves all of those together. How
        // small depends on the habit drawn: +0.5 to +1.5 points for the third hand, hence the low bar.
        for ((name, pair) in rows.entries.drop(1)) {
            val (drawn, personal) = pair
            assertTrue(personal.rightPct >= drawn.rightPct - 0.5, "$name: ${drawn.rightPct} → ${personal.rightPct}")
            assertTrue(personal.wrongPct <= drawn.wrongPct + 0.3, "$name, wrong words: ${drawn.wrongPct} → ${personal.wrongPct}")
        }
        for ((name, pair) in rows.entries.drop(2)) {
            val (drawn, personal) = pair
            assertTrue(personal.rightPct > drawn.rightPct + 0.3, "$name: ${drawn.rightPct} → ${personal.rightPct}")
        }
    }

    private companion object {
        const val TRAINING_WORDS = 400
        const val LONG_TRAINING_WORDS = 4000
        const val TEST_WORDS = 2000
        const val HABIT_SEED = 7L
    }
}
