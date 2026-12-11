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

import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.DictateFloatingButtonShowWhen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Decision E6: the "Immer sichtbar" mode, and the keyboard check that decides whether the button steps
 * aside. The second part is the reported failure: in a work profile another keyboard is on screen while
 * the private profile's selected keyboard is still ours, and the button vanished next to the foreign one.
 */
class BubbleAlwaysAndKeyboardTest {

    private val own = "de.fabs.pad"
    private val gboard = "com.google.android.inputmethod.latin"
    private val idle = DictateController.UiState.Idle

    /** The controller's whole decision for one moment, with the same wiring it uses. */
    private fun shown(
        showWhen: DictateFloatingButtonShowWhen,
        imePackage: String?,
        imeVisible: Boolean = imePackage != null,
        focused: Boolean = false,
        enabled: Boolean = true,
        screenOn: Boolean = true,
        allowedInApp: Boolean = true,
        recognitionActive: Boolean = false,
        locked: Boolean = false,
    ): Boolean {
        val ownShown = BubbleVisibility.isOwnKeyboard(imePackage, own) && imeVisible
        return BubbleVisibility.shouldShow(
            enabled = enabled,
            focused = focused,
            keyboardRequired = showWhen.keyboardRequired,
            keyboardShown = imeVisible,
            state = idle,
            hiddenByOwnKeyboard = BubbleVisibility.hiddenByOwnKeyboard(ownShown, showWhen.besideDictateKeyboard),
            recognitionActive = recognitionActive,
            screenOn = screenOn,
            allowedInApp = allowedInApp,
            always = showWhen.alwaysVisible,
            locked = locked,
        )
    }

    // --- Lock screen ----------------------------------------------------------------------------

    @Test
    fun `locked never shows, in every mode`() {
        for (mode in DictateFloatingButtonShowWhen.values()) {
            assertFalse(shown(mode, imePackage = gboard, focused = true, locked = true), "$mode")
            assertFalse(shown(mode, imePackage = null, locked = true), "$mode")
        }
    }

    @Test
    fun `always comes back after unlocking`() {
        assertFalse(shown(DictateFloatingButtonShowWhen.ALWAYS, null, locked = true))
        assertTrue(shown(DictateFloatingButtonShowWhen.ALWAYS, null, locked = false))
    }

    @Test
    fun `locked beats a running dictation`() {
        assertFalse(
            BubbleVisibility.shouldShow(
                enabled = true, focused = true, keyboardRequired = false, keyboardShown = false,
                state = DictateController.UiState.Recording(startedAtMs = 0L), hiddenByOwnKeyboard = false,
                recognitionActive = false, screenOn = true, allowedInApp = true, always = true, locked = true,
            ),
        )
    }

    // --- ALWAYS ---------------------------------------------------------------------------------

    @Test
    fun `always shows with no focused field and no keyboard`() {
        assertTrue(shown(DictateFloatingButtonShowWhen.ALWAYS, imePackage = null, focused = false))
    }

    @Test
    fun `always shows beside any keyboard, the own one included`() {
        assertTrue(shown(DictateFloatingButtonShowWhen.ALWAYS, imePackage = gboard))
        assertTrue(shown(DictateFloatingButtonShowWhen.ALWAYS, imePackage = own))
        assertTrue(shown(DictateFloatingButtonShowWhen.ALWAYS, imePackage = gboard, focused = true))
    }

    @Test
    fun `always still yields to screen off, the app filter, a system voice session and the master switch`() {
        assertFalse(shown(DictateFloatingButtonShowWhen.ALWAYS, null, screenOn = false))
        assertFalse(shown(DictateFloatingButtonShowWhen.ALWAYS, null, allowedInApp = false))
        assertFalse(shown(DictateFloatingButtonShowWhen.ALWAYS, null, recognitionActive = true))
        assertFalse(shown(DictateFloatingButtonShowWhen.ALWAYS, null, enabled = false))
    }

    @Test
    fun `the other modes still need a field`() {
        assertFalse(shown(DictateFloatingButtonShowWhen.FIELD_SELECTED, imePackage = null, focused = false))
        assertTrue(shown(DictateFloatingButtonShowWhen.FIELD_SELECTED, imePackage = null, focused = true))
        assertFalse(shown(DictateFloatingButtonShowWhen.KEYBOARD_OPEN, imePackage = null, focused = true))
    }

    @Test
    fun `always is the fourth mode and says what it changes`() {
        with(DictateFloatingButtonShowWhen.ALWAYS) {
            assertTrue(alwaysVisible)
            assertFalse(keyboardRequired)
            assertTrue(besideDictateKeyboard)
        }
        listOf(
            DictateFloatingButtonShowWhen.FIELD_SELECTED,
            DictateFloatingButtonShowWhen.KEYBOARD_OPEN,
            DictateFloatingButtonShowWhen.ALSO_WITH_DICTATE_KEYBOARD,
        ).forEach { assertFalse(it.alwaysVisible) }
        assertEquals(4, DictateFloatingButtonShowWhen.entries.size)
        // The default of the preference is unchanged.
        assertEquals("FIELD_SELECTED", DictateFloatingButtonShowWhen.entries.first().name)
    }

    // --- the work-profile fix ---------------------------------------------------------------------

    @Test
    fun `a foreign keyboard no longer hides the button`() {
        assertTrue(shown(DictateFloatingButtonShowWhen.FIELD_SELECTED, imePackage = gboard, focused = true))
        assertTrue(shown(DictateFloatingButtonShowWhen.KEYBOARD_OPEN, imePackage = gboard, focused = true))
    }

    @Test
    fun `the own keyboard still hides it, unless the mode asks for both`() {
        assertFalse(shown(DictateFloatingButtonShowWhen.FIELD_SELECTED, imePackage = own, focused = true))
        assertFalse(shown(DictateFloatingButtonShowWhen.KEYBOARD_OPEN, imePackage = own, focused = true))
        assertTrue(shown(DictateFloatingButtonShowWhen.ALSO_WITH_DICTATE_KEYBOARD, imePackage = own, focused = true))
    }

    @Test
    fun `an unreadable keyboard package does not hide the button`() {
        // A keyboard is on screen, but its package could not be read.
        assertTrue(
            shown(DictateFloatingButtonShowWhen.FIELD_SELECTED, imePackage = null, imeVisible = true, focused = true),
        )
        assertFalse(BubbleVisibility.isOwnKeyboard(null, own))
        assertFalse(BubbleVisibility.isOwnKeyboard("", own))
    }

    @Test
    fun `no keyboard window is not the own keyboard`() {
        assertFalse(BubbleVisibility.isOwnKeyboard(null, own))
        assertTrue(BubbleVisibility.isOwnKeyboard(own, own))
        assertFalse(BubbleVisibility.isOwnKeyboard(gboard, own))
    }

    @Test
    fun `with several keyboard windows ours wins, else the first readable one`() {
        assertEquals(own, BubbleVisibility.pickImePackage(listOf(gboard, own), own))
        assertEquals(gboard, BubbleVisibility.pickImePackage(listOf(null, gboard), own))
        assertNull(BubbleVisibility.pickImePackage(listOf(null, ""), own))
        assertNull(BubbleVisibility.pickImePackage(emptyList(), own))
    }

    // --- clipboard fallback -----------------------------------------------------------------------

    @Test
    fun `a dictation with no field goes to the clipboard and says so`() {
        val clipboard = mutableListOf<String>()
        val outcome = BubbleDelivery.deliver("Hallo Welt", commit = { false }, copyToClipboard = { clipboard += it })
        assertEquals(BubbleDelivery.Outcome.COPIED_TO_CLIPBOARD, outcome)
        assertEquals(listOf("Hallo Welt"), clipboard)
    }

    @Test
    fun `a field that takes the text leaves the clipboard alone`() {
        val clipboard = mutableListOf<String>()
        val written = mutableListOf<String>()
        val outcome = BubbleDelivery.deliver("Hallo", commit = { written += it; true }, copyToClipboard = { clipboard += it })
        assertEquals(BubbleDelivery.Outcome.INSERTED, outcome)
        assertEquals(listOf("Hallo"), written)
        assertTrue(clipboard.isEmpty())
    }

    @Test
    fun `a sink that throws is a failed write, not a lost text`() {
        val clipboard = mutableListOf<String>()
        val outcome = BubbleDelivery.deliver("Text", commit = { error("service gone") }, copyToClipboard = { clipboard += it })
        assertEquals(BubbleDelivery.Outcome.COPIED_TO_CLIPBOARD, outcome)
        assertEquals(listOf("Text"), clipboard)
    }

    @Test
    fun `silence is nothing to lose`() {
        val clipboard = mutableListOf<String>()
        var asked = false
        val outcome = BubbleDelivery.deliver("", commit = { asked = true; false }, copyToClipboard = { clipboard += it })
        assertEquals(BubbleDelivery.Outcome.INSERTED, outcome)
        assertFalse(asked)
        assertTrue(clipboard.isEmpty())
    }

    @Test
    fun `the recovery step copies only after a real failure`() {
        val clipboard = mutableListOf<String>()
        assertFalse(BubbleDelivery.recoverRefusedInsert(committed = true, text = "x") { clipboard += it })
        assertFalse(BubbleDelivery.recoverRefusedInsert(committed = false, text = "") { clipboard += it })
        assertTrue(clipboard.isEmpty())
        assertTrue(BubbleDelivery.recoverRefusedInsert(committed = false, text = "x") { clipboard += it })
        assertEquals(listOf("x"), clipboard)
    }

    // --- position ---------------------------------------------------------------------------------

    private val keyboard = ImeBounds(left = 0, top = 1500, right = 1080, bottom = 2400)

    @Test
    fun `a bubble standing on the keyboard is lifted above its top edge`() {
        // 150 tall at y = 1700: inside the keyboard. Lifted so its bottom sits 10 px above the keyboard.
        assertEquals(1500 - 150 - 10, BubblePlacement.yAboveKeyboard(x = 900, y = 1700, width = 150, height = 150, ime = keyboard, gap = 10))
    }

    @Test
    fun `a bubble overlapping only with its lower part is lifted too`() {
        assertEquals(1350, BubblePlacement.yAboveKeyboard(x = 900, y = 1400, width = 150, height = 150, ime = keyboard))
    }

    @Test
    fun `a bubble clear of the keyboard stays where its anchor put it`() {
        assertEquals(600, BubblePlacement.yAboveKeyboard(x = 900, y = 600, width = 150, height = 150, ime = keyboard))
        // Right above the keyboard, touching but not overlapping.
        assertEquals(1350, BubblePlacement.yAboveKeyboard(x = 900, y = 1350, width = 150, height = 150, ime = keyboard))
    }

    @Test
    fun `it returns when the keyboard goes away`() {
        val anchored = 1700
        val lifted = BubblePlacement.yAboveKeyboard(900, anchored, 150, 150, keyboard)
        assertTrue(lifted < anchored)
        // The anchor was never rewritten, so asking again without a keyboard gives the old place back.
        assertEquals(anchored, BubblePlacement.yAboveKeyboard(900, anchored, 150, 150, null))
    }

    @Test
    fun `a keyboard that does not span the bubble sideways is not in its way`() {
        val floating = ImeBounds(left = 100, top = 1500, right = 700, bottom = 2000)
        assertEquals(1700, BubblePlacement.yAboveKeyboard(x = 900, y = 1700, width = 150, height = 150, ime = floating))
        assertEquals(1700 - 1700 + 1500 - 150, BubblePlacement.yAboveKeyboard(x = 300, y = 1700, width = 150, height = 150, ime = floating))
    }

    @Test
    fun `empty or missing bounds change nothing, and the result never leaves the screen`() {
        assertEquals(1700, BubblePlacement.yAboveKeyboard(900, 1700, 150, 150, ImeBounds(0, 0, 0, 0)))
        assertEquals(1700, BubblePlacement.yAboveKeyboard(900, 1700, 150, 150, null))
        // A keyboard taller than the room above it: clamped to the top of the screen rather than negative.
        assertEquals(0, BubblePlacement.yAboveKeyboard(0, 100, 150, 150, ImeBounds(0, 100, 1080, 2400)))
    }

    @Test
    fun `bounds of two keyboard windows are joined`() {
        val joined = ImeBounds(0, 1500, 1080, 2400).union(ImeBounds(100, 1400, 700, 1500))
        assertEquals(ImeBounds(0, 1400, 1080, 2400), joined)
    }
}
