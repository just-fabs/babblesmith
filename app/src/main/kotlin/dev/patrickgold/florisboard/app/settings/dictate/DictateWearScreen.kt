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

package dev.patrickgold.florisboard.app.settings.dictate

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Shop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.util.launchUrl
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import org.florisboard.lib.compose.stringRes

/**
 * Wear OS companion settings (#106/#130): the two watch-related options that are also mirrored on the
 * watch's own Dictate app. Changing either here re-publishes the settings snapshot to the watch, and
 * the watch can flip the same toggles back (the change syncs to the phone via the Data Layer).
 *
 *  - **Settings sync** (Babblesmith, off by default): write the settings snapshot to the Wear data layer when a
 *    watch is connected. API keys are never part of it; the watch is tether-only.
 *  - **Auto-rewording on the watch**: apply the same auto-rewording to watch dictations as on the phone
 *    (tethered ones are reworded by the phone, standalone ones by the watch).
 */
@Composable
fun DictateWearScreen() = FlorisScreen {
    title = stringRes(R.string.dictate__wear_title)
    previewFieldVisible = true
    iconSpaceReserved = true

    val prefs by FlorisPreferenceStore

    content {
        val context = LocalContext.current
        // Babblesmith: the Play Store install helper pointed at the original's listing and was removed.
        SwitchPreference(
            prefs.dictate.wearStandaloneEnabled,
            icon = Icons.Default.Key,
            modifier = Modifier.settingsSearchAnchor("dictate__wear_standalone_title"),
            title = stringRes(R.string.dictate__wear_sync_title),
            summary = stringRes(R.string.dictate__wear_sync_summary),
        )
        SwitchPreference(
            prefs.dictate.wearAutoRewordingEnabled,
            icon = Icons.Default.AutoFixHigh,
            modifier = Modifier.settingsSearchAnchor("dictate__wear_auto_rewording_title"),
            title = stringRes(R.string.dictate__wear_auto_rewording_title),
            summary = stringRes(R.string.dictate__wear_auto_rewording_summary),
        )
    }
}
