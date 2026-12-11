/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 * Modified by just-fabs (Babblesmith), 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.data.prompts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class PromptRulesTest : FunSpec({

    test("a snippet is the text between its brackets, as written") {
        snippetBodyOf("[Best regards,]") shouldBe "Best regards,"
        snippetBodyOf("[\nBest regards,\nJannis]") shouldBe "\nBest regards,\nJannis"
        snippetBodyOf("[]") shouldBe ""
        snippetBodyOf("Fix the grammar [if any]").shouldBeNull()
        snippetBodyOf("[").shouldBeNull()
        snippetBodyOf(null).shouldBeNull()
    }

    test("an automatic prompt works on the dictation even when it was saved with the switch off") {
        // The shape of the e-mail report: an automatic prompt without "requires selection" got only its
        // own instruction, and the model's "please send me the text" replaced every dictation.
        promptRequiresSelection("Rewrite the dictated text.", requiresSelection = false, autoApply = true) shouldBe true
        promptRequiresSelection("Rewrite the dictated text.", requiresSelection = true, autoApply = true) shouldBe true
    }

    test("a prompt that is only tapped keeps what was chosen for it") {
        promptRequiresSelection("Share a fun fact.", requiresSelection = false, autoApply = false) shouldBe false
        promptRequiresSelection("Make it formal.", requiresSelection = true, autoApply = false) shouldBe true
    }

    test("a snippet never works on text, automatic or not") {
        promptRequiresSelection("[Best regards,]", requiresSelection = true, autoApply = true) shouldBe false
        promptRequiresSelection("[Best regards,]", requiresSelection = true, autoApply = false) shouldBe false
    }
    // promptInputSource knows nothing of the selection on purpose: partly selected or not, same outcome.
    test("a prompt that requires text takes the whole field, whatever is selected") {
        promptInputSource(null, requiresSelection = true, { "Hello" }) shouldBe PromptInputSource.WholeField
    }

    test("a prompt that requires text does nothing in an empty field") {
        promptInputSource(null, requiresSelection = true, { "" }) shouldBe PromptInputSource.Empty
        promptInputSource(null, requiresSelection = true, { "  \n" }) shouldBe PromptInputSource.Empty
    }

    test("an explicit override wins over the field") {
        promptInputSource("given", requiresSelection = true, { "Hello" }) shouldBe PromptInputSource.Override("given")
        promptInputSource("given", requiresSelection = true, { "" }) shouldBe PromptInputSource.Override("given")
    }

    test("the field is not read for a free prompt or an override") {
        var reads = 0
        val read = { reads++; "Hello" }
        promptInputSource(null, requiresSelection = false, read) shouldBe PromptInputSource.None
        promptInputSource("given", requiresSelection = true, read) shouldBe PromptInputSource.Override("given")
        promptInputSource("given", requiresSelection = false, read) shouldBe PromptInputSource.Override("given")
        reads shouldBe 0
        promptInputSource(null, requiresSelection = true, read) shouldBe PromptInputSource.WholeField
        reads shouldBe 1
    }

    test("a free prompt takes no input") {
        promptInputSource(null, requiresSelection = false, { "Hello" }) shouldBe PromptInputSource.None
    }
})
