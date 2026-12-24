/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.clipboard

import dev.patrickgold.florisboard.ime.clipboard.provider.ClipboardItem
import dev.patrickgold.florisboard.ime.clipboard.provider.ItemType
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

/** What the clipboard history keeps of private things. */
class ClipboardPrivacyTest {
    private val now = 1_000_000L

    private fun clip(text: String, ageSeconds: Int, sensitive: Boolean = false, pinned: Boolean = false) = ClipboardItem(
        type = ItemType.TEXT, text = text, uri = null, creationTimestampMs = now - ageSeconds * 1000L,
        isPinned = pinned, mimeTypes = listOf("text/plain"), isSensitive = sensitive,
    )

    @Test
    fun `nothing is kept in incognito mode`() {
        assertTrue(keepsInHistory(historyEnabled = true, incognito = false))
        assertFalse(keepsInHistory(historyEnabled = true, incognito = true))
        assertFalse(keepsInHistory(historyEnabled = false, incognito = false))
    }

    @Test
    fun `a sensitive clip goes once it is old enough, everything else stays`() {
        val due = clip("password", ageSeconds = 20, sensitive = true)
        val items = listOf(
            due,
            clip("fresh code", ageSeconds = 19, sensitive = true),
            clip("pinned password", ageSeconds = 500, sensitive = true, pinned = true),
            clip("ordinary", ageSeconds = 500),
        )
        assertEquals(listOf(due), expiredSensitiveClips(items, maxAgeSeconds = 20, nowMs = now))
    }
}
