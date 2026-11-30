/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.smartbar

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.FlorisImeService
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.ime.nlp.NlpManager
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.nlpManager
import kotlinx.coroutines.delay
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggColumn
import org.florisboard.lib.snygg.ui.SnyggIcon
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import androidx.compose.runtime.collectAsState

/** What the centre of the strip shows in place of the suggestions. */
private enum class StripMode { SUGGESTIONS, QUESTION, CONFIRMATION }

/** The line shown for a moment after "Add". [alreadyKnown] when the word was in the dictionary already. */
private data class Confirmation(val word: String, val alreadyKnown: Boolean)

/** The word may shrink like a suggestion does before the ellipsis takes over (same floor as the chips). */
private const val ASK_WORD_MIN_FONT_RATIO = 0.75f

/**
 * The centre of the strip: the suggestions as always, or — while [NlpManager.dictionaryPrompt] holds a
 * question (E8) — the question "Add to dictionary?" in their place. Same height as the suggestions, so
 * the keyboard below never moves, and it is not part of the key area, so typing is unaffected.
 */
@Composable
fun CandidatesOrDictionaryPrompt(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val nlpManager by context.nlpManager()
    val prompt by nlpManager.dictionaryPrompt.collectAsState()

    // Kept so the question can still be drawn while it fades out (the flow is already null by then).
    val lastPrompt = remember { arrayOfNulls<NlpManager.DictionaryPrompt>(1) }
    prompt?.let { lastPrompt[0] = it }
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    LaunchedEffect(confirmation) {
        if (confirmation != null) {
            delay(DictionaryPromptDisplay.CONFIRMATION_MS)
            confirmation = null
        }
    }

    val mode = when {
        DictionaryPromptDisplay.showsQuestion(prompt?.word) -> StripMode.QUESTION
        confirmation != null -> StripMode.CONFIRMATION
        else -> StripMode.SUGGESTIONS
    }
    Crossfade(
        targetState = mode,
        modifier = modifier.fillMaxSize(),
        animationSpec = tween(DictionaryPromptDisplay.FADE_MS),
        label = "dictionaryPromptCrossfade",
    ) { shown ->
        when (shown) {
            StripMode.SUGGESTIONS -> CandidatesRow()
            StripMode.QUESTION -> lastPrompt[0]?.let { standing ->
                DictionaryPromptRow(
                    prompt = standing,
                    onAdd = {
                        FlorisImeService.inputFeedbackController()?.keyLongPress()
                        when (nlpManager.acceptDictionaryPrompt()) {
                            NlpManager.AddToDictionaryResult.ADDED ->
                                confirmation = Confirmation(standing.word, alreadyKnown = false)
                            NlpManager.AddToDictionaryResult.ALREADY_PRESENT ->
                                confirmation = Confirmation(standing.word, alreadyKnown = true)
                            NlpManager.AddToDictionaryResult.UNAVAILABLE -> Unit
                        }
                    },
                    onDecline = {
                        FlorisImeService.inputFeedbackController()?.keyPress()
                        nlpManager.declineDictionaryPrompt()
                    },
                )
            }
            StripMode.CONFIRMATION -> confirmation?.let { DictionaryPromptConfirmation(it) }
        }
    }
}

@Composable
private fun DictionaryPromptRow(
    prompt: NlpManager.DictionaryPrompt,
    onAdd: () -> Unit,
    onDecline: () -> Unit,
) {
    // Taps in the first moments are ignored: the finger may already be on its way to a suggestion.
    val shownAt = remember(prompt) { SystemClock.uptimeMillis() }
    fun armed() = DictionaryPromptDisplay.isTapArmed(shownAt, SystemClock.uptimeMillis())

    val word = prompt.word
    val shortWord = remember(word) { DictionaryPromptDisplay.shortenMiddle(word) }
    val quotedWord = stringRes(R.string.suggestion__ask_add__word, "word" to shortWord)
    val question = stringRes(R.string.suggestion__ask_add__question)
    val addLabel = stringRes(R.string.suggestion__ask_add__add)
    val noLabel = stringRes(R.string.suggestion__ask_add__no)
    // The spoken texts carry the whole word, however far it is cut on screen.
    val promptSpoken = stringRes(R.string.suggestion__ask_add__a11y_prompt, "word" to word)
    val addSpoken = stringRes(R.string.suggestion__ask_add__a11y_add, "word" to word)
    val noSpoken = stringRes(R.string.suggestion__ask_add__a11y_no)

    SnyggRow(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Plain text, not tappable: a habitual tap where the best suggestion used to be does nothing.
        SnyggColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 4.dp, end = 8.dp)
                .clearAndSetSemantics {
                    contentDescription = promptSpoken
                    liveRegion = LiveRegionMode.Polite
                },
            verticalArrangement = Arrangement.Center,
        ) {
            SnyggText(
                elementName = FlorisImeUi.SmartbarAskAddWord.elementName,
                text = quotedWord,
                fontWeight = FontWeight.Bold,
                autoSizeMinRatio = ASK_WORD_MIN_FONT_RATIO,
                overflow = TextOverflow.MiddleEllipsis,
            )
            SnyggText(
                elementName = FlorisImeUi.SmartbarAskAddQuestion.elementName,
                text = question,
            )
        }
        // The tap area is the full strip height and at least 96 / 56 dp wide; the visible pill inside it
        // is the 32 dp one from the mock-up. Both areas sit side by side with no dead gap.
        AskButton(
            elementName = FlorisImeUi.SmartbarAskAddYes.elementName,
            label = addLabel,
            spoken = addSpoken,
            minTapWidth = 96.dp,
            minPillWidth = 92.dp,
            fontWeight = FontWeight.Medium,
            onTap = { if (armed()) onAdd() },
        )
        AskButton(
            elementName = FlorisImeUi.SmartbarAskAddNo.elementName,
            label = noLabel,
            spoken = noSpoken,
            minTapWidth = 56.dp,
            minPillWidth = 52.dp,
            fontWeight = null,
            onTap = { if (armed()) onDecline() },
        )
    }
}

@Composable
private fun AskButton(
    elementName: String,
    label: String,
    spoken: String,
    minTapWidth: Dp,
    minPillWidth: Dp,
    fontWeight: FontWeight?,
    onTap: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(min = minTapWidth)
            .clickable(role = Role.Button, onClick = onTap)
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        SnyggBox(
            elementName = elementName,
            modifier = Modifier
                .height(32.dp)
                .widthIn(min = minPillWidth),
            contentAlignment = Alignment.Center,
        ) {
            // Plain Text on purpose: SnyggText would paint the pill's background and padding a second
            // time inside the box. The colour comes from the box's style via LocalContentColor.
            Text(
                text = label,
                color = LocalContentColor.current,
                fontSize = 14.sp,
                fontWeight = fontWeight,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun DictionaryPromptConfirmation(confirmation: Confirmation) {
    val text = if (confirmation.alreadyKnown) {
        stringRes(R.string.suggestion__already_in_dictionary, "word" to confirmation.word)
    } else {
        stringRes(
            R.string.suggestion__ask_add__added,
            "word" to DictionaryPromptDisplay.shortenMiddle(confirmation.word),
        )
    }
    val spoken = if (confirmation.alreadyKnown) {
        text
    } else {
        stringRes(R.string.suggestion__ask_add__a11y_added, "word" to confirmation.word)
    }
    SnyggRow(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp)
            .clearAndSetSemantics {
                contentDescription = spoken
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (!confirmation.alreadyKnown) {
            SnyggIcon(
                elementName = FlorisImeUi.SmartbarAskAddCheck.elementName,
                imageVector = Icons.Default.Check,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        SnyggText(
            elementName = FlorisImeUi.SmartbarAskAddWord.elementName,
            text = text,
            fontWeight = FontWeight.Normal,
            autoSizeMinRatio = ASK_WORD_MIN_FONT_RATIO,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}
