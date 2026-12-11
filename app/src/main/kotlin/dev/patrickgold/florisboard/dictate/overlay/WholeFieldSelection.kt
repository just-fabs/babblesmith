/*
 * Copyright (C) 2026 just-fabs (Babblesmith), based on Dictate by DevEmperor
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

/**
 * Whether the whole field is selected for real, decided from what the field reports **after** the select
 * request — not from the request's return value (a TextView answers false when 0..L is already set, and
 * some apps answer true and apply it late or never).
 *
 * Returns [text] when the read-back still shows exactly that text and a selection spanning all of it
 * (either direction); null otherwise: empty field, only part selected, a bare cursor, or text that changed
 * in between. A prompt result replaces the selection, so anything short of this would leave the rest of
 * the field standing next to the reworded text (the text twice over).
 */
internal fun confirmedWholeField(text: String, readBackText: String?, start: Int, end: Int): String? {
    if (text.isBlank() || readBackText != text) return null
    return if (minOf(start, end) == 0 && maxOf(start, end) == text.length) text else null
}
