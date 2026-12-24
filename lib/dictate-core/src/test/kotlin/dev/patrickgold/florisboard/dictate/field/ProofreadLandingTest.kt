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

    context("before the text is selected for the write") {
        /** What the keyboard sees of [field]: 256 characters in front of the cursor, 128 behind it. */
        fun shows(read: String, field: FieldText) = ProofreadLanding.stillShows(
            read, field.cursor, field.text.take(field.cursor).takeLast(256), field.text.drop(field.cursor).take(128),
        )
        val long = (1..200).joinToString(" ") { "Wort$it" }

        test("nothing was typed, wherever the cursor stands") {
            for (cursor in 0..source.length) shows(source, FieldText(source, cursor)) shouldBe true
        }

        test("a key at the end, in the middle and at the start") {
            for (cursor in listOf(source.length, 7, 0)) {
                shows(source, FieldText(source, cursor).insert("U")) shouldBe false
            }
        }

        test("a character deleted at the end, in the middle and at the start") {
            for (cursor in listOf(source.length, 7, 1)) {
                shows(source, FieldText(source, cursor).replaceBeforeCursor(1, "")) shouldBe false
            }
            shows("aaaa", FieldText("aaaa").replaceBeforeCursor(1, "")) shouldBe false
        }

        test("the field was emptied, or filled anew") {
            shows(source, FieldText("")) shouldBe false
            shows(source, FieldText("Neu")) shouldBe false
        }

        test("a text longer than what the keyboard sees of it") {
            for (cursor in listOf(long.length, 700, 0)) {
                shows(long, FieldText(long, cursor)) shouldBe true
                shows(long, FieldText(long, cursor).insert("U")) shouldBe false
            }
            for (cursor in listOf(long.length, 700, 1)) {
                shows(long, FieldText(long, cursor).replaceBeforeCursor(1, "")) shouldBe false
            }
        }

        test("a stretch is selected: the next key is meant for it") {
            ProofreadLanding.stillShows(source, cursor = 11, before = "Er ist ", after = " gestern da") shouldBe false
        }

        test("the field cannot say: decided once it is selected, as before") {
            ProofreadLanding.stillShows(source, cursor = 3, before = null, after = "") shouldBe true
            ProofreadLanding.stillShows(source, cursor = 3, before = "", after = null) shouldBe true
        }

        test("the keyboard has lost track of the cursor") {
            ProofreadLanding.stillShows(source, cursor = null, before = "", after = "") shouldBe false
        }
    }
})
