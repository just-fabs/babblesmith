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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * E13 Fix B: a letter left out, typed twice or swapped must not lose against a word of the same length
 * that merely sits a key away. At the state after Fix A the beam's `mich` beat `nicht` for `nich` and
 * `hure` beat `hier` for `hire`, and the wrong word was swapped in silently: the length-changing word
 * carried a flat penalty of two whole keys, and a swap was never in the touch reading at all.
 *
 * Fixed cases, run through the shipping readers and [AutoCommitDecision] on the shipped `de.json`, at the
 * default level. Two things are held, each case on its own terms (see [Case]):
 *
 *  - the intended word leads (or, where two readings explain the typo about equally well, is among the
 *    first three the strip offers), and
 *  - no *wrong* word is swapped in silently. Where the lead is too small to act on, nothing is swapped:
 *    the typo stays, the right word is one tap away.
 */
class GermanLengthSlipTest {

    private val dict = GermanEvalDict(EvalKeyboard.readDict("de.json"))

    /**
     * @param leads the intended word is the first correction the edit path offers.
     * @param swapped it is also what Space puts in (otherwise: nothing, never another word).
     * @param restoredAs the umlaut restoration claims the slot (`baer` is also `Bär` spelled without ä), and
     *   that is by design and not part of this fix: what Space puts in is then this word.
     */
    private class Case(
        val typed: String, val meant: String, val leads: Boolean, val swapped: Boolean, val restoredAs: String? = null,
    )

    private fun check(c: Case) {
        val p = GermanEvalDecision.decide(c.typed, GermanEvalKeyboard.tapsFor(c.typed.lowercase()), dict)
        val state = "${c.typed} → ${c.meant}: lead=${p.top} margin=${p.topMargin} cost=${p.topTouchCost} " +
            "route=${p.route} offered=${p.offered.take(4)} committed=${p.committed(AutoCorrectStrength.BALANCED)}"
        val committed = p.committed(AutoCorrectStrength.BALANCED)?.lowercase()
        if (c.leads) assertEquals(c.meant, p.top?.lowercase(), "lead: $state")
        else assertTrue(p.offered.take(3).any { it.lowercase() == c.meant }, "among the first three offers: $state")
        assertEquals(c.restoredAs?.lowercase() ?: if (c.swapped) c.meant else null, committed, "silent swap: $state")
    }

    // A letter left out.
    @Test fun nichIsNicht() = check(Case("nich", "nicht", leads = true, swapped = false))
    @Test fun ichtIsNicht() = check(Case("icht", "nicht", leads = true, swapped = false))

    // Two letters swapped.
    @Test fun hireIsHier() = check(Case("hire", "hier", leads = true, swapped = false))
    @Test fun baerIsAber() = check(Case("baer", "aber", leads = true, swapped = false, restoredAs = "Bär"))

    // A letter typed twice: `dass` and `hast` are one neighbouring key away and explain the typo about as
    // well, so the right word is offered (second) and nothing is swapped in.
    @Test fun daasIsDas() = check(Case("daas", "das", leads = false, swapped = false))
    @Test fun haatIsHat() = check(Case("haat", "hat", leads = false, swapped = false))
}
