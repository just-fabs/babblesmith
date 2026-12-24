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

class RewordingLockTest : FunSpec({

    test("a password field locks prompts and proofreading, incognito or not") {
        for (incognito in listOf(false, true)) for (proofreading in listOf(false, true)) {
            RewordingLock.of(passwordField = true, incognito, proofreading) shouldBe RewordingLock.PASSWORD
        }
    }

    test("an incognito field locks the proofreading only") {
        RewordingLock.of(passwordField = false, incognito = true, proofreading = true) shouldBe RewordingLock.INCOGNITO
        RewordingLock.of(passwordField = false, incognito = true, proofreading = false) shouldBe null
    }

    test("any other field locks nothing") {
        RewordingLock.of(passwordField = false, incognito = false, proofreading = true) shouldBe null
        RewordingLock.of(passwordField = false, incognito = false, proofreading = false) shouldBe null
    }
})
