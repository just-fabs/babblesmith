/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.field

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** What may happen in a field while the proofreading waits for the model, and where the answer then goes. */
class ProofreadLandingTest : FunSpec({

    val source = "Er ist seid gestern da"
    val corrected = "Er ist seit gestern da"
    val app = 7

    fun landing(fieldNow: Any?, selectedNow: String?, text: String = corrected) =
        ProofreadLanding.of(source, text, readFrom = app, fieldNow = fieldNow, selectedNow = selectedNow)

    test("nothing happened: the corrected text is written") {
        landing(app, source) shouldBe ProofreadLanding.WRITE
    }

    test("another field or another app: nothing is written, whatever is selected there") {
        landing(app + 1, null) shouldBe ProofreadLanding.REFUSE
        landing(app + 1, "https://example.org") shouldBe ProofreadLanding.REFUSE
        landing(app + 1, source) shouldBe ProofreadLanding.REFUSE
    }

    test("a tap into the field took the selection away: the text is not put in a second time") {
        landing(app, null) shouldBe ProofreadLanding.REFUSE
    }

    test("typing went on: what was typed stays, even if all of it is selected again") {
        landing(app, null) shouldBe ProofreadLanding.REFUSE
        landing(app, "X") shouldBe ProofreadLanding.REFUSE
        landing(app, "$source.") shouldBe ProofreadLanding.REFUSE
    }

    test("a key pressed while the model answers takes nothing away: nothing is selected then") {
        val typed = FieldText(source).insert("U")
        typed.text shouldBe source + "U"
        landing(app, typed.selectAll().selectedText) shouldBe ProofreadLanding.REFUSE
    }

    test("the keyboard's own field was closed: its text does not go into the app") {
        ProofreadLanding.of(source, corrected, readFrom = "TRANSLATE", fieldNow = app, selectedNow = null) shouldBe
            ProofreadLanding.REFUSE
        ProofreadLanding.of(source, corrected, readFrom = "TRANSLATE", fieldNow = app, selectedNow = source) shouldBe
            ProofreadLanding.REFUSE
    }

    test("the keyboard is closed and there is no field: no success is reported") {
        landing(null, null) shouldBe ProofreadLanding.REFUSE
        ProofreadLanding.of(source, corrected, readFrom = null, fieldNow = null, selectedNow = null) shouldBe
            ProofreadLanding.REFUSE
    }

    test("nothing to correct: never written, wherever the user is") {
        landing(app, source, text = source) shouldBe ProofreadLanding.RELEASE
        landing(app + 1, null, text = source) shouldBe ProofreadLanding.RELEASE
    }
})
