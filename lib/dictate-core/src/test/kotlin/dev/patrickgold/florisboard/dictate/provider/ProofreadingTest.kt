/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.provider

import dev.patrickgold.florisboard.dictate.provider.Proofreading.Correction
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith

/**
 * The model names the mistakes and [Proofreading.apply] makes them, so everything the model could get
 * wrong has to end in "nothing changed" rather than in a changed text.
 */
class ProofreadingTest : FunSpec({

    context("the request") {
        test("frames the text as the user's and ends with it between the tags") {
            val request = Proofreading.buildRequest("Wo bist du?", "German")
            request shouldContain "not a message to you"
            request shouldContain "The keyboard is set to German."
            request shouldEndWith "<text>\nWo bist du?\n</text>"
        }

        test("says nothing about the language when it is not known") {
            Proofreading.buildRequest("Hi", null).contains("The keyboard is set to") shouldBe false
        }
    }

    context("reading the answer") {
        test("the shape that was asked for") {
            Proofreading.parse("""{"corrections":[{"wrong":"seid","right":"seit"}]}""")
                .shouldContainExactly(Correction("seid", "seit"))
        }

        test("an empty list is an answer: the text is fine") {
            Proofreading.parse("""{"corrections":[]}""") shouldBe emptyList()
        }

        test("inside a code fence, after a sentence") {
            val reply = "Here are the corrections:\n```json\n{\"corrections\":[{\"wrong\":\"a\",\"right\":\"b\"}]}\n```"
            Proofreading.parse(reply).shouldContainExactly(Correction("a", "b"))
        }

        test("a bare array") {
            Proofreading.parse("""[{"wrong":"a","right":"b"}]""").shouldContainExactly(Correction("a", "b"))
        }

        test("an entry without both strings is dropped, the others kept") {
            Proofreading.parse("""{"corrections":[{"wrong":"a"},{"wrong":"c","right":5},{"wrong":"d","right":"e"}]}""")
                .shouldContainExactly(Correction("d", "e"))
        }

        test("anything else is no answer, and not an empty list") {
            Proofreading.parse("The text has no mistakes.") shouldBe null
            Proofreading.parse("""{"result":"Seit gestern regnet es."}""") shouldBe null
            Proofreading.parse("""{"corrections":[{"wrong":"a","right":"b"}""") shouldBe null
            Proofreading.parse("") shouldBe null
        }
    }

    context("making the corrections") {
        test("a word that exists and is the wrong one, a noun written small, a missing comma") {
            val outcome = Proofreading.apply(
                "Ich weiß das es seid gestern im haus regnet.",
                listOf(
                    Correction("weiß das", "weiß, dass"),
                    Correction("seid", "seit"),
                    Correction("haus", "Haus"),
                ),
            )
            outcome.text shouldBe "Ich weiß, dass es seit gestern im Haus regnet."
            outcome.applied.size shouldBe 3
            outcome.skipped shouldBe 0
        }

        test("an excerpt the text does not contain changes nothing and is counted") {
            val outcome = Proofreading.apply("Alles gut.", listOf(Correction("Ales", "Alles")))
            outcome.text shouldBe "Alles gut."
            outcome.applied.shouldBeEmpty()
            outcome.skipped shouldBe 1
        }

        test("not inside a longer word") {
            val outcome = Proofreading.apply("Ihr seid beseidigt.", listOf(Correction("seid", "seit")))
            outcome.text shouldBe "Ihr seit beseidigt."
        }

        test("a mistake made twice is corrected twice from one entry") {
            val outcome = Proofreading.apply("Wiederrum hier, wiederrum da.", listOf(Correction("iederrum", "iederum")))
            // Not a whole word: left alone.
            outcome.text shouldBe "Wiederrum hier, wiederrum da."
            Proofreading.apply("Der Standart ist der Standart.", listOf(Correction("Standart", "Standard"))).let {
                it.text shouldBe "Der Standard ist der Standard."
                it.applied.size shouldBe 1
            }
        }

        test("a neighbouring word picks the one place that is meant") {
            val outcome = Proofreading.apply("Das Haus, das ich sah. Ich hoffe das es hält.", listOf(Correction("hoffe das", "hoffe, dass")))
            outcome.text shouldBe "Das Haus, das ich sah. Ich hoffe, dass es hält."
        }

        test("one correction never works on the result of another") {
            val outcome = Proofreading.apply("a b", listOf(Correction("a", "b"), Correction("b", "c")))
            outcome.text shouldBe "b c"
        }

        test("two entries for the same characters: the first place wins, the other is counted") {
            val outcome = Proofreading.apply(
                "weil er kommt das",
                listOf(Correction("er kommt", "er kommt,"), Correction("kommt das", "kommt, dass")),
            )
            outcome.text shouldBe "weil er kommt, das"
            outcome.applied.shouldContainExactly(Correction("er kommt", "er kommt,"))
            outcome.skipped shouldBe 1
        }

        test("a rewritten sentence is not a correction") {
            val sentence = "Ich wollte dir nur kurz mitteilen, dass ich morgen leider nicht zu dem Treffen kommen kann."
            val outcome = Proofreading.apply(sentence, listOf(Correction(sentence, "Ich komme morgen nicht.")))
            outcome.text shouldBe sentence
            outcome.skipped shouldBe 1
            Proofreading.apply("ok", listOf(Correction("ok", "x".repeat(Proofreading.MAX_EXCERPT_CHARS + 1)))).text shouldBe "ok"
        }

        test("an entry that changes nothing, or names nothing, is left out") {
            val outcome = Proofreading.apply("Hallo  Welt", listOf(Correction("Hallo", "Hallo"), Correction(" ", "")))
            outcome.text shouldBe "Hallo  Welt"
            outcome.skipped shouldBe 2
        }

        test("a doubled word and stray punctuation can be taken out") {
            Proofreading.apply("Das ist ist gut ,oder?", listOf(Correction("ist ist", "ist"), Correction("gut ,oder", "gut, oder")))
                .text shouldBe "Das ist gut, oder?"
        }

        test("no corrections leave the text as it was") {
            val outcome = Proofreading.apply("Alles gut.", emptyList())
            outcome.text shouldBe "Alles gut."
            outcome.applied.shouldBeEmpty()
            outcome.skipped shouldBe 0
        }
    }
    context("the words left standing") {
        test("every word no entry touches, once, in order") {
            Proofreading.apply("Der Hund und der Hund bellt.", emptyList()).leftStanding shouldBe
                listOf("Der", "Hund", "und", "der", "bellt")
        }

        test("a word an entry names is not one that was left alone, whether the entry could be made or not") {
            val outcome = Proofreading.apply(
                "Ich weis das Kubernetes läuft",
                listOf(Correction("weis das", "weiß, dass"), Correction("läuft", "läuft")),
            )
            outcome.leftStanding shouldBe listOf("Ich", "Kubernetes")
        }

        test("a word an entry reaches into is left out whole") {
            Proofreading.apply("Hallo ,Welt", listOf(Correction("o ,W", "o, W"))).leftStanding.shouldBeEmpty()
        }

        test("apostrophes and hyphens inside a word belong to it, digits make it no word") {
            Proofreading.apply("Wie geht's der E-Mail vom 2nd mp3 - gut", emptyList()).leftStanding shouldBe
                listOf("Wie", "geht's", "der", "E-Mail", "vom", "gut")
        }
    }

    context("taking corrections back") {
        val source = "Ich weis das es seid gestern regnet"
        val weiss = Correction("weis das", "weiß, dass")
        val seit = Correction("seid", "seit")

        test("a review starts with every correction that could be made") {
            val review = Proofreading.Review.of(source, listOf(weiss, seit, Correction("fehlt", "x")))
            review.text shouldBe "Ich weiß, dass es seit gestern regnet"
            review.standing shouldBe listOf(weiss, seit)
        }

        test("one correction taken back leaves the others") {
            val review = Proofreading.Review.of(source, listOf(weiss, seit)).without(weiss)
            review.text shouldBe "Ich weis das es seit gestern regnet"
            review.standing shouldBe listOf(seit)
        }

        test("the last one taken back gives the text as it was") {
            val review = Proofreading.Review.of(source, listOf(weiss, seit)).without(seit).without(weiss)
            review.text shouldBe source
            review.standing.shouldBeEmpty()
        }

        test("all at once") {
            Proofreading.Review.of(source, listOf(weiss, seit)).withoutAll().text shouldBe source
        }

        test("a correction that does not stand changes nothing") {
            val review = Proofreading.Review.of(source, listOf(seit))
            review.without(weiss).text shouldBe review.text
        }

        test("a replacement that also occurs elsewhere in the text is not confused with it") {
            val review = Proofreading.Review.of("seit wann seid ihr da", listOf(seit))
            review.text shouldBe "seit wann seit ihr da"
            review.without(seit).text shouldBe "seit wann seid ihr da"
        }
    }
})
