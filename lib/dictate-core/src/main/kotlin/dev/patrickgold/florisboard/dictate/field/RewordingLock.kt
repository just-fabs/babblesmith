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

/** Why the text of a field must not go to the rewording model. */
enum class RewordingLock {
    PASSWORD,
    INCOGNITO;

    companion object {
        /**
         * What locks a prompt, live or not, or the proofreading, in the field it is for; null when nothing does.
         * A password never goes out. In an incognito field a prompt stays available, because the user picked
         * that prompt for that text; the proofreading does not.
         */
        fun of(passwordField: Boolean, incognito: Boolean, proofreading: Boolean): RewordingLock? = when {
            passwordField -> PASSWORD
            incognito && proofreading -> INCOGNITO
            else -> null
        }
    }
}
