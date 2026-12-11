/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.text.keyboard

import dev.patrickgold.florisboard.ime.text.gestures.SwipeAction
import dev.patrickgold.florisboard.ime.text.gestures.SwipeGesture
import dev.patrickgold.florisboard.ime.text.gestures.swipeCommitDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** R9-M1: the sideways cursor step must not break a slanted swipe that carries a one-shot action. */
class SpaceGlideAcrossTest {
    private val accept = SwipeAction.ACCEPT_FIRST_SUGGESTION

    private fun may(
        vertical: SwipeAction?,
        x: Int,
        y: Int,
        committed: Boolean = false,
        sideways: Boolean = false,
    ) = SpaceGlide.mayGlideAcross(committed, sideways, vertical, x, y)

    // Rot, wenn schon 2 Einheiten (8 dp) seitlicher Abweichung beim Wisch nach oben den Cursor bewegen.
    @Test fun slantedSwipeUpToTheLimitDoesNotPressArrow() {
        assertFalse(may(accept, x = 2, y = -3))
        assertFalse(may(accept, x = 4, y = -6))
        // und dieser Wisch gilt weiterhin als "hoch"
        assertEquals(SwipeGesture.Direction.UP, swipeCommitDirection(4, -6, 6))
    }

    // Rot, wenn ein klar seitlicher Wisch nicht mehr gleitet.
    @Test fun clearlySidewaysMovementGlidesAsBefore() {
        assertTrue(may(accept, x = 3, y = -1))
        assertTrue(may(accept, x = -6, y = 2))
        assertTrue(may(accept, x = 5, y = 0))
    }

    // Rot, wenn nach ausgelöster Aktion weiter geglitten wird, auch bei seitlicher Bewegung.
    @Test fun noGlideAfterTheActionFired() {
        assertFalse(may(accept, x = 9, y = -6, committed = true))
        assertFalse(may(SwipeAction.MOVE_CURSOR_UP, x = 9, y = -6, committed = true))
    }

    // Rot, wenn mit Einstellung Cursor hoch/runter oder ohne Aktion etwas anders läuft als vor der Änderung.
    @Test fun cursorOrNoActionOnTheVerticalKeepsTheOldBehaviour() {
        for (action in listOf(SwipeAction.MOVE_CURSOR_UP, SwipeAction.MOVE_CURSOR_DOWN, SwipeAction.NO_ACTION, null)) {
            assertTrue(may(action, x = 2, y = -3), "$action")
            assertTrue(may(action, x = 1, y = 6), "$action")
        }
    }

    // Rot, wenn ein einmal begonnenes seitliches Gleiten bei kurzer senkrechter Drift abreißt.
    @Test fun glideOnceStartedSidewaysContinues() {
        assertTrue(may(accept, x = 8, y = -6, sideways = true))
    }

    // Rot, wenn die Grenze nicht beim Maß von SWIPE_COMMIT_DOMINANCE (1,5) liegt.
    @Test fun dominanceBoundary() {
        assertTrue(may(accept, x = 6, y = -4))
        assertFalse(may(accept, x = 5, y = -4))
    }
}
