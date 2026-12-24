/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * `DictateController.proofread` needs an Android context and cannot run on the JVM. Its decisions are pure
 * functions with tests of their own (`ProofreadLanding`, `RewordingLock`, `Proofreading`); this reads the
 * source to see that they are asked, and asked before the step they guard.
 */
class ProofreadWiringTest {

    private val source: String = listOf(
        File("src/main/kotlin/dev/patrickgold/florisboard/dictate/DictateController.kt"),
        File("app/src/main/kotlin/dev/patrickgold/florisboard/dictate/DictateController.kt"),
    ).first { it.isFile }.readText()

    /** The body of the member function [name], up to the brace that closes it. */
    private fun body(name: String): String {
        val start = source.indexOf("    fun $name(")
        assertTrue(start >= 0, "$name not found")
        return source.substring(start, source.indexOf("\n    }\n", start))
    }

    private fun assertOrder(body: String, vararg steps: String) {
        val at = steps.map { step -> body.indexOf(step).also { assertTrue(it >= 0, "missing: $step") } }
        assertEquals(at.sorted(), at, "wrong order of ${steps.toList()}")
    }

    @Test
    fun aLockedFieldIsRefusedBeforeItIsRead() {
        assertOrder(body("proofread"), "refuseLockedField(appContext, proofreading = true)", "sink.fullText()", "sink.selectWholeField()")
        assertOrder(body("applyPrompt"), "refuseLockedField(appContext, proofreading = false)", "prompt.snippetBody()", "sink.fullText()")
    }

    @Test
    fun theFieldIsComparedBeforeTheTextIsSentAndBeforeItIsWritten() {
        val body = body("proofread")
        assertOrder(
            body, "val mark = sink.mark()", "sink.selectWholeField()", "if (sink.mark()?.field != mark?.field)",
            "requestRewordRaw(", "ProofreadLanding.of(", "ProofreadLanding.WRITE ->", "writeToSink(",
        )
        assertEquals(body.indexOf("writeToSink("), body.lastIndexOf("writeToSink("), "one write, behind the check")
    }

    @Test
    fun theSelectionIsTakenBackOnEveryWayOut() {
        assertOrder(body("proofread"), "catch (e: CancellationException)", "} finally {", "sink.release(it, selected)")
    }
}
