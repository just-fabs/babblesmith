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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * `DictateController` and `KeyboardManager` need an Android context and cannot run on the JVM. Their decisions
 * are pure functions with tests of their own (`ProofreadLanding`, `RewordingLock`, `Proofreading`); this reads
 * the source to see that they are asked, with what, and before the step they guard.
 */
class ProofreadWiringTest {

    private val source = read("dictate/DictateController.kt")

    private fun read(path: String): String = listOf("src", "app/src")
        .map { File("$it/main/kotlin/dev/patrickgold/florisboard/$path") }.first { it.isFile }.readText()

    /** The body of the member function [name], up to the brace that closes it. */
    private fun body(name: String): String {
        val start = Regex("^    (private )?(suspend )?fun $name\\(", RegexOption.MULTILINE).find(source)?.range?.first
        assertNotNull(start, "$name not found")
        return source.substring(start, source.indexOf("\n    }\n", start))
    }

    private fun assertOrder(body: String, vararg steps: String) {
        var from = 0
        for (step in steps) {
            val at = body.indexOf(step, from)
            assertTrue(at >= 0, "missing, or not in this order: $step")
            from = at + step.length
        }
    }

    private fun String.onOneLine() = replace(Regex("\\s+"), " ")

    @Test
    fun aLockedFieldIsRefusedBeforeItIsRead() {
        assertOrder(body("proofread"), "refuseLockedField(appContext, proofreading = true)", "sink.fullText()", "sink.selectWholeField()")
        assertOrder(body("applyPrompt"), "refuseLockedField(appContext, proofreading = false)", "sink.fullText()", "requestReword(")
    }

    @Test
    fun aSnippetSendsNothingAndIsNotLocked() {
        assertOrder(body("applyPrompt"), "prompt.snippetBody()", "writeToSink(sink, snippet)", "return", "refuseLockedField(")
    }

    @Test
    fun aLivePromptIsRefusedBeforeItRecords() {
        assertOrder(
            body("startLivePrompt"), "else ->", "outputTarget = target",
            "if (refuseLockedField(context.applicationContext, proofreading = false)) return",
            "livePromptArmed = true", "startRecording(context)",
        )
    }

    /** Every recording ends here: the chip tapped while dictating, the spoken command word, a resend. */
    @Test
    fun aSpokenInstructionIsRefusedBeforeTheSelectionIsRead() {
        assertOrder(
            body("finalizeAndCommit"), "val wantsLive = live || spokenCommand != null",
            "if (wantsLive && refuseLockedField(appContext, proofreading = false)) {", "return",
            ".selectedText()", "requestReword(",
        )
    }

    @Test
    fun theVoiceInputTellsAPasswordFieldFromAnIncognitoOne() {
        assertOrder(body("refuseLockedField"), "RewordingLock.of(isPasswordField(context)")
        assertOrder(body("isPasswordField"), "OutputTarget.RECOGNITION_SERVICE -> recognitionFieldPassword")
        assertOrder(
            read("dictate/recognition/DictateVoiceInputMethodService.kt").onOneLine(),
            "sensitiveField = keepsOutOfHistory(info), passwordField = isPasswordField(info)",
        )
        assertOrder(
            read("dictate/recognition/RecognitionSession.kt"),
            "DictateController.startRecognition(appContext, sensitiveField, passwordField)",
        )
        assertOrder(body("startRecognition"), "recognitionFieldPassword = passwordField", "startRecording(context)")
    }

    /** Formatting, automatic prompts and queued ones would send a dictated password to the model as well. */
    @Test
    fun aDictatedPasswordSkipsTheAutomaticSteps() {
        assertOrder(body("rewordingLockedForDictation"), "RewordingLock.of(", "isPasswordField(context)", "proofreading = false")
        assertOrder(
            body("finalizeAndCommit"), "if (rewordingLockedForDictation(appContext)) {", "_pendingPrompts.value = emptyList()",
            "} else {", "appendAutoApplySnippets(", "postProcessTranscript(", "applyPendingPrompts(",
        )
        assertOrder(body("buildChatAudioInstruction"), "!rewordingLockedForDictation(context)", "AUTO_FORMATTING_PROMPT")
    }

    /** What stays selected while the model answers is replaced by the next key press. */
    @Test
    fun nothingStaysSelectedWhileTheModelAnswers() {
        assertOrder(
            body("proofread"), "val mark = sink.mark()", "sink.selectWholeField()",
            "if (sink.mark()?.field != mark?.field)", "sink.release(", "requestRewordRaw(",
        )
    }

    @Test
    fun theFieldIsSelectedAgainAndComparedBeforeItIsWritten() {
        val body = body("proofread")
        assertOrder(
            body.substringAfter("requestRewordRaw("), "outcome.text == source -> ProofreadLanding.RELEASE",
            "sink.mark()?.field != mark.field -> ProofreadLanding.REFUSE",
            "!ProofreadLanding.stillShows(",
            "source, sink.mark()?.cursor, sink.textBeforeCursor(256), sink.textAfterCursor(128),",
            ") -> ProofreadLanding.REFUSE", "sink.selectWholeField() == null",
            "ProofreadLanding.of(", "ProofreadLanding.WRITE ->", "writeToSink(",
        )
        assertEquals(body.indexOf("writeToSink("), body.lastIndexOf("writeToSink("), "one write, behind the check")
    }

    /** With the field or the text as they were read, the comparison would always agree. */
    @Test
    fun whatIsComparedIsReadJustThen() {
        assertOrder(
            body("proofread").onOneLine(),
            "ProofreadLanding.of( source, outcome.text, readFrom = mark.field, fieldNow = sink.mark()?.field, " +
                "selectedNow = sink.wholeSelection(), )",
        )
    }

    @Test
    fun theSelectionIsTakenBackOnEveryWayOut() {
        assertOrder(body("proofread"), "catch (e: CancellationException)", "} finally {", "sink.release(it, null)")
    }

    @Test
    fun aTakeBackIsComparedLikeTheWriteBeforeAnythingIsSelected() {
        val body = body("takeBackCorrection")
        assertOrder(
            body, "val landing = when {", "sink.mark()?.field != session.field -> ProofreadLanding.REFUSE",
            "!ProofreadLanding.stillShows(",
            "review.text, sink.mark()?.cursor, sink.textBeforeCursor(256), sink.textAfterCursor(128),",
            ") -> ProofreadLanding.REFUSE", "sink.selectWholeField() == null", "ProofreadLanding.of(",
            "if (landing == ProofreadLanding.WRITE) {", "writeToSink(sink, next.text)",
        )
        assertOrder(
            body.onOneLine(),
            "ProofreadLanding.of( review.text, next.text, readFrom = session.field, fieldNow = sink.mark()?.field, " +
                "selectedNow = sink.wholeSelection(), )",
        )
        for (once in listOf("writeToSink(", "sink.selectWholeField()")) {
            assertEquals(body.indexOf(once), body.lastIndexOf(once), "$once once, behind the check")
        }
    }

    /** A tap on a line of the list takes back that correction, the button all of them; never the other way round. */
    @Test
    fun oneCorrectionIsTakenBackAloneAndAllOnlyByTheButton() {
        assertOrder(
            body("takeBackCorrection"),
            "val next = if (correction == null) review.withoutAll() else review.without(correction)",
            "writeToSink(sink, next.text)",
        )
        val ui = read("dictate/ui/DictateSmartbarUi.kt")
        assertOrder(
            ui.onOneLine(),
            "ProofreadReviewPopup( corrections = review, onTakeBack = { DictateController.takeBackCorrection(context, it) },",
            "DictateController.ErrorAction.UNDO_PROOFREAD -> {",
            "onClick = { DictateController.takeBackCorrection(context, null) },",
            "private fun ProofreadReviewPopup(", "for (correction in corrections) {", ".clickable { onTakeBack(correction) }",
        )
        assertEquals(2, ui.split("takeBackCorrection(").size - 1, "one call for a line, one for the button")
    }

    @Test
    fun aTakeBackKnowsTheFieldTheCorrectionsWereWrittenInto() {
        assertOrder(body("proofread"), "val mark = sink.mark()", "ProofreadSession(review, outputTarget, mark.field)")
        assertOrder(body("takeBackCorrection"), "ProofreadSession(next, session.target, session.field)")
    }

    @Test
    fun aRefusedTakeBackSaysSoAndLeavesNothingSelected() {
        assertOrder(
            body("takeBackCorrection"), "selectedFrom = sink.mark()", "sink.selectWholeField()",
            "landing == ProofreadLanding.REFUSE ->", "R.string.dictate__notice_proofread_changed",
            "} finally {", "sink.release(it, null)",
        )
    }

    /** A recording started in the moment the app takes to select its text keeps the field and its state. */
    @Test
    fun aTakeBackGivesWayToWhatTheUserStartedMeanwhile() {
        assertOrder(
            body("takeBackCorrection"),
            "fun superseded() = _state.value !== notice && _state.value !is UiState.Idle",
            "sink.selectWholeField() == null || superseded()", "writeToSink(",
            "if (superseded()) return@launch", "_state.value = when {",
        )
    }

    @Test
    fun nothingIsTakenBackInALockedField() {
        assertOrder(
            body("takeBackCorrection").onOneLine(), "outputTarget = session.target",
            "if (refuseLockedField(appContext, proofreading = true)) { proofreadSession = null return }",
            "sink(appContext)", "sink.selectWholeField()",
        )
    }

    @Test
    fun wordsAreLearnedOnlyBehindTheComparisonAndInTheSameField() {
        assertOrder(
            body("proofread").onOneLine(),
            "ProofreadLanding.REFUSE -> { _state.value = proofreadFieldChanged(appContext) return@launch }",
            "if (corrections != null && mark != null && sink.mark()?.field == mark.field) { " +
                "learnFromProofreading(appContext, outcome.leftStanding) }",
        )
        assertOrder(
            body("learnFromProofreading"), "if (outputTarget != OutputTarget.IME || words.isEmpty()) return",
            "if (!prefs.dictate.proofreadLearnsWords.get()) return", "learnProofreadWords(words)",
        )
    }

    @Test
    fun everythingTheModelCalledWrongIsKeptFromLearning() {
        assertOrder(
            body("proofread"), "val corrections = Proofreading.parse(reply)",
            "Proofreading.apply(source, corrections.orEmpty(), Proofreading.excerpts(reply))",
        )
    }

    @Test
    fun nothingIsLearnedFromAPrivateFieldAndNothingOfTheTextIsLogged() {
        val learn = read("ime/nlp/NlpManager.kt").substringAfter("fun learnProofreadWords(").substringBefore("\n    }\n")
        assertOrder(
            learn.onOneLine(), "!prefs.wordLearningIsOn) return",
            "keyboardManager.activeState.isIncognitoMode || !wordSuggestionsWanted() || " +
                "editorInstance.activeInfo.inputAttributes.variation in PASSWORD_VARIATIONS || " +
                "editorInstance.activeInfo.inputAttributes.flagTextNoSuggestions if (isPrivate) return",
            "scope.launch", "learnTypedWord(",
        )
        assertEquals(
            listOf("android.util.Log.e(LEARN_LOG_TAG, \"learnProofreadWords failed: \${e.javaClass.name}\")"),
            learn.lines().filter { "Log." in it || "flog" in it }.map { it.trim() },
        )
        for (name in listOf("proofread", "takeBackCorrection", "learnFromProofreading")) {
            assertTrue("Log." !in body(name) && "flog" !in body(name), "$name writes nothing to the log")
        }
    }

    /** Whether a sighting counts is decided at the row (`LearnedWordsDaoWithdrawTest`); here, that it is asked. */
    @Test
    fun proofreadingGivesAWordItsFirstSightingOnlyAndNeverPromotesIt() {
        assertOrder(
            read("ime/nlp/latin/LatinLanguageProvider.kt").substringAfter("override suspend fun learnTypedWord(").onOneLine(),
            "val entry = if (origin == WordOrigin.PROOFREAD) { " +
                "LearnedWordsStore.noteOnce(appContext, trimmed, folded, lang) } else { " +
                "LearnedWordsStore.note(appContext, trimmed, folded, lang, weight) }",
        )
        assertOrder(
            read("ime/dictionary/LearnedWordsStore.kt").substringAfter("suspend fun noteOnce(").substringBefore("\n    }\n"),
            "dao().noteWordOnce(word, key, lang, nowSeconds())",
        )
        val learn = read("ime/nlp/NlpManager.kt").substringAfter("fun learnProofreadWords(").substringBefore("\n    }\n")
        assertOrder(learn, "origin = WordOrigin.PROOFREAD")
        assertTrue("promote" !in learn, "a proofreading puts nothing into the personal dictionary")
    }

    @Test
    fun theActionIsGreyedOutInPasswordAndIncognitoFields() {
        val enabled = read("ime/keyboard/KeyboardManager.kt")
            .substringAfter("override fun evaluateEnabled(").substringBefore("override fun evaluateVisible(")
        assertOrder(
            enabled.substringAfter("KeyCode.DICTATE_PROOFREAD -> {").substringBefore("KeyCode.").onOneLine(),
            "DictateController.isRewordingEnabled() && RewordingLock.of( " +
                "passwordField = state.keyVariation == KeyVariation.PASSWORD, " +
                "incognito = state.isIncognitoMode, proofreading = true, ) == null",
        )
    }
}
