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

/**
 * The literal text of a snippet prompt — everything between the square brackets — or `null` if the
 * prompt is an instruction for the AI model instead.
 *
 * A prompt whose text is wrapped in `[…]` is inserted verbatim, with no network call: that is the
 * snippet mechanism the prompt chips, the typed triggers (issue #283), the strip icon and the automatic
 * chain on the phone and the watch all share.
 */
fun snippetBodyOf(raw: String?): String? {
    val text = raw.orEmpty()
    return if (text.length >= 2 && text.startsWith("[") && text.endsWith("]")) {
        text.substring(1, text.length - 1)
    } else {
        null
    }
}

/**
 * Whether a prompt works on text — the selection, or the dictation it runs on — given what was stored
 * for it.
 *
 * An automatic prompt always does. It runs on a dictation, and that is the only text it has: sent
 * without it, the model answers the bare instruction ("I'm ready to rewrite your text, please send
 * it"), and that answer replaced every dictation. The editor locks the switch on for such a prompt;
 * this also covers prompts saved before it did, imports and library entries.
 *
 * A snippet never does, because it is written as it stands.
 */
fun promptRequiresSelection(prompt: String?, requiresSelection: Boolean, autoApply: Boolean): Boolean = when {
    snippetBodyOf(prompt) != null -> false
    autoApply -> true
    else -> requiresSelection
}

/** What a tapped prompt works on; see [promptInputSource]. */
sealed interface PromptInputSource {
    /** Free prompt: it generates from its own instruction alone. */
    data object None : PromptInputSource

    /** The caller supplied the text (e.g. a transcript); it is used as given. */
    data class Override(val text: String) : PromptInputSource

    /** The whole field is selected, read and replaced — a selection that already exists is ignored. */
    data object WholeField : PromptInputSource

    /** The field holds no text: there is nothing to operate on, so nothing happens. */
    data object Empty : PromptInputSource
}

/**
 * Decides which text a tapped prompt works on. A prompt that requires text always takes the whole
 * field, never just the highlighted part: the result replaces the whole selection, so the user gets
 * the same outcome whether or not something happened to be selected. An explicit [selectionOverride]
 * still wins, and a free prompt takes no input.
 *
 * [fieldText] is read only when the whole field is the candidate: reading it can be IPC (the bubble) that
 * even moves the cursor on some Android versions, so a free prompt or an override must not trigger it.
 * It does not know the selection on purpose.
 */
fun promptInputSource(
    selectionOverride: String?,
    requiresSelection: Boolean,
    fieldText: () -> String,
): PromptInputSource = when {
    selectionOverride != null -> PromptInputSource.Override(selectionOverride)
    !requiresSelection -> PromptInputSource.None
    fieldText().isBlank() -> PromptInputSource.Empty
    else -> PromptInputSource.WholeField
}
