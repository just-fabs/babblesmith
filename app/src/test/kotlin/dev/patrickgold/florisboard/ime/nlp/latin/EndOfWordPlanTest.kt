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

class EndOfWordPlanTest {
    @Test
    fun correctionPlanCorrectsAndDoesNotLearn() {
        assertEquals(EndOfWordPlan(correct = true, learnNormally = false, rememberKept = false), EndOfWordPlan.of(false, true))
    }

    @Test
    fun plainWordLearnsNormallyAndIsNotRemembered() {
        assertEquals(EndOfWordPlan(correct = false, learnNormally = true, rememberKept = false), EndOfWordPlan.of(false, false))
    }

    @Test
    fun correctionPlusRetypingTakesTheNormalLearningPathNotTheTrustedOne() {
        // Kept word: never corrected (even if the corrector still has a replacement), ordinary learning, remembered.
        val plan = EndOfWordPlan.of(keepAsTyped = true, hasCorrection = true)
        assertEquals(EndOfWordPlan(correct = false, learnNormally = true, rememberKept = true), plan)
    }
}
