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

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Guard (R17-S2, E13): how often does the autocorrect replace a correctly typed word that the English
 * dictionary does not hold — measured over the whole decision ([GermanEvalDecision.decide], the class
 * that rebuilds `suggest()` from the shipping parts, with `en.json` and a QWERTY keyboard), per level.
 *
 * Fix B changed the edit path for every language (penalties for missing / doubled / swapped letters,
 * [AutoCommitDecision] instead of "had candidates before", reading with an empty beam).
 * [AutocorrectEvalTest] only runs the beam and could not see that. This test can.
 *
 * Sample (fixed): the plain a–z, three-or-more-letter words of `de.json` that `en.json` does not hold,
 * 1500 drawn with `Random(SEED)`, typed dead-centre on the keys. German words are the stand-in for
 * "valid words the English dictionary lacks" (names, foreign words, new words), the same stand-in the
 * review used. Not a product test: no bigram context, no user dictionary, synthetic QWERTY.
 *
 * Bands = today's measured value + a reserve (see [BANDS]). AGGRESSIVE replaced 3 of 1504 words more with
 * Fix B than before (lead, 21.12.2026: accepted, AGGRESSIVE is not the default level); the guard only
 * keeps it from growing. No rule was changed for this test.
 */
class EnglishAutocorrectGuardTest {

    private companion object {
        const val SEED = 20261221L
        const val SAMPLE = 1500

        /** QWERTY key distance, the way the provider reads the rendered layout. */
        val sqDistance: (Char, Char) -> Float? = { a, b ->
            if (a == b) {
                0f
            } else {
                val layout = EvalKeyboard.layout
                val ia = layout.indexOf(a)
                val ib = layout.indexOf(b)
                if (ia < 0 || ib < 0) null else layout.sqDistanceBetween(ia, ib)
            }
        }

        /**
         * Allowed number of replaced words of [SAMPLE] per level: measured value + reserve.
         *
         * | level      | measured (Seed 20261221, QWERTY) | reserve | band |
         * |------------|---------------------------------:|--------:|-----:|
         * | CAUTIOUS   |                  60 of 1500 = 4.0 % |      +5 |   65 |
         * | BALANCED   |                  82 of 1500 = 5.5 % |      +5 |   87 |
         * | AGGRESSIVE |                 109 of 1500 = 7.3 % |      +5 |  114 |
         *
         * The sample is fixed, so the measurement is exact; the reserve of 5 words (0.3 points) only keeps
         * an unrelated change in the shared parts from turning this red by one word. The figures differ from
         * the review's probe (QWERTZ taps, other sample) and are not comparable with it.
         */
        val BANDS: Map<AutoCorrectStrength, Int> = mapOf(
            AutoCorrectStrength.CAUTIOUS to 65,
            AutoCorrectStrength.BALANCED to 87,
            AutoCorrectStrength.AGGRESSIVE to 114,
        )
    }

    @Test
    fun correctlyTypedWordsUnknownToEnglishAreNotReplacedMoreOftenThanToday() {
        val started = System.nanoTime()
        val en = GermanEvalDict(EvalKeyboard.readDict("en.json"))
        val pool = EvalKeyboard.readDict("de.json").keys
            .map { it.lowercase() }
            .filter { w -> EvalKeyboard.typeable(w) && !en.freq.containsKey(w) }
            .distinct()
            .sorted()
        assertTrue(pool.size > SAMPLE, "the pool must be larger than the sample, got ${pool.size}")
        val sample = pool.shuffled(Random(SEED)).take(SAMPLE)

        val replaced = IntArray(AutoCorrectStrength.entries.size)
        val examples = Array(AutoCorrectStrength.entries.size) { ArrayList<String>() }
        for (word in sample) {
            val pending = GermanEvalDecision.decide(
                word, EvalKeyboard.tapsFor(word), en,
                layout = EvalKeyboard.layout, sqDistance = sqDistance, germanRestoration = false,
            )
            AutoCorrectStrength.entries.forEachIndexed { i, strength ->
                val committed = pending.committed(strength)
                if (committed != null && committed.lowercase() != word) {
                    replaced[i]++
                    if (examples[i].size < 8) examples[i].add("$word→$committed")
                }
            }
        }
        println()
        println("=== Englisch über den ganzen Weg (Seed $SEED, ${sample.size} Wörter, Pool ${pool.size}) ===")
        val violations = ArrayList<String>()
        AutoCorrectStrength.entries.forEachIndexed { i, strength ->
            println("${strength.name}: ${replaced[i]} von ${sample.size} = %.2f %% ersetzt, Band ≤ ${BANDS.getValue(strength)}; z. B. ${examples[i]}".format(replaced[i] * 100.0 / sample.size))
            if (replaced[i] > BANDS.getValue(strength)) violations.add("${strength.name}: ${replaced[i]} > ${BANDS.getValue(strength)}")
        }
        println("Laufzeit: %.1f s".format((System.nanoTime() - started) / 1e9))
        assertTrue(violations.isEmpty(), "Englisch: richtige Wörter öfter ersetzt als bisher:\n" + violations.joinToString("\n"))
    }
}
