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

/** The on-screen rectangle of the visible keyboard window, in screen pixels. Free of Android types. */
data class ImeBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val isEmpty: Boolean get() = right <= left || bottom <= top

    /** The smallest rectangle holding both, for a keyboard that shows more than one window. */
    fun union(other: ImeBounds): ImeBounds = ImeBounds(
        minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom),
    )
}

/**
 * Keeps the floating button from being covered by the keyboard (decision E6).
 *
 * The bubble's anchor ([BubbleAnchor]) says where the user parked it and is never touched by this: the
 * result is only where the window is drawn *now*. When the keyboard goes away the same call returns the
 * anchored position again, which is the "comes back afterwards" without anything to remember.
 *
 * Plain arithmetic on purpose, like [BubbleAnchor], so it is provable without a phone.
 */
object BubblePlacement {

    /**
     * The y to draw a bubble at, given where its anchor puts it ([y]) and the keyboard on screen ([ime]).
     *
     * All values are in the same coordinate space (screen pixels). If the bubble's box overlaps the keyboard
     * window it is lifted so that its bottom edge sits [gap] above the keyboard's top edge; otherwise [y]
     * is returned unchanged. [ime] null (no keyboard, or its bounds unreadable) changes nothing.
     */
    fun yAboveKeyboard(x: Int, y: Int, width: Int, height: Int, ime: ImeBounds?, gap: Int = 0): Int {
        if (ime == null || ime.isEmpty) return y
        val overlapsX = x < ime.right && x + width > ime.left
        val overlapsY = y + height > ime.top && y < ime.bottom
        if (!overlapsX || !overlapsY) return y
        return (ime.top - height - gap).coerceAtLeast(0)
    }
}
