/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.gif

import androidx.annotation.StringRes
import dev.patrickgold.florisboard.R

/**
 * The services GIFs can come from. Each needs the user's own key and is searched on its own: KLIPY and GIPHY
 * both forbid mixing their results with another service's in one grid.
 *
 * A further service is an entry here, a [GifProvider] and its key.
 */
enum class GifSource(
    val displayName: String,
    @param:StringRes val searchPlaceholder: Int,
    @param:StringRes val attribution: Int,
    /** Whether an inserted GIF may stay in the "recently used" row. GIPHY allows no stored media links. */
    val keepsRecents: Boolean,
) {
    KLIPY("KLIPY", R.string.gif__search_placeholder, R.string.gif__powered_by, keepsRecents = true),
    GIPHY("GIPHY", R.string.gif__search_placeholder_giphy, R.string.gif__powered_by_giphy, keepsRecents = false),
}

/** The service to ask: the [selected] one if it is [configured], else the first that is, else none. */
fun activeGifSource(selected: GifSource, configured: Collection<GifSource>): GifSource? =
    selected.takeIf { it in configured } ?: GifSource.entries.firstOrNull { it in configured }
