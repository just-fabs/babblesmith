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

package dev.patrickgold.florisboard.dictate.wear

import android.content.Context
import android.util.Log
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.data.prompts.PromptsDatabaseHelper
import dev.patrickgold.florisboard.dictate.sync.DictateWearProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import org.florisboard.lib.kotlin.collectIn

/**
 * Publishes the phone's Dictate settings to the Wearable Data Layer (#106).
 *
 * Two callers:
 *  - [DictateWearService] re-publishes on demand when the watch asks ([DictateWearProtocol.PATH_SYNC_REQUEST]).
 *  - [startPublishingOnChange] (from `FlorisApplication`) watches the relevant phone settings and
 *    re-publishes whenever any of them changes, so the replicated DataItem on the watch is always current
 *    — the watch then reflects accent/provider/key/prompt changes the moment it next reads them, instead
 *    of only after an explicit round-trip request.
 */
object DictateWearPublisher {

    private val prefs by FlorisPreferenceStore

    /**
     * Serialize the current settings and put them on the Data Layer for the watch, but only when the user
     * switched the sync on and a watch is connected; never with API keys (see [WearSync]).
     */
    suspend fun publish(context: Context) {
        WearSync.publish(PlayServicesWearChannel(context), prefs.dictate.wearStandaloneEnabled.get()) {
            PhoneWearSettingsResolver.resolve(context, prefs)
        }
    }

    /**
     * Once per install: deletes the settings data items that earlier versions wrote, which carried the API
     * keys, even without a watch. A failure is logged and retried at the next start.
     */
    suspend fun purgeOldItems(context: Context) {
        val done = WearSync.purgeOldItems(PlayServicesWearChannel(context), prefs.dictate.wearKeyItemsPurged.get())
        if (done && !prefs.dictate.wearKeyItemsPurged.get()) {
            prefs.dictate.wearKeyItemsPurged.set(true)
            Log.i(TAG, "settings: old data items deleted")
        } else if (!done) {
            Log.w(TAG, "settings: deleting old data items failed, will retry at next start")
        }
    }

    /**
     * Re-publish whenever a watch-relevant setting changes. Call once after the preference store is
     * loaded. Debounced so a burst of edits (e.g. typing custom words) collapses into a single push.
     *
     * Every preference [PhoneWearSettingsResolver.resolve] reads belongs here. The list was written for
     * transcription (#106) and never followed the rewording fields (#130): a change of the rewording
     * provider, the switches or the automatic prompts reached a standalone watch only when it asked again.
     * `WearPublisherCoverageTest` now fails when a read preference is missing from it.
     */
    fun startPublishingOnChange(context: Context, scope: CoroutineScope) {
        scope.launch { runCatching { purgeOldItems(context) } }
        merge(
            prefs.theme.accentColor.asFlow().map {},
            prefs.dictate.transcriptionProviderId.asFlow().map {},
            prefs.dictate.providerAccounts.asFlow().map {},
            prefs.dictate.activeInputLanguage.asFlow().map {},
            prefs.dictate.stylePromptSelection.asFlow().map {},
            prefs.dictate.stylePromptCustom.asFlow().map {},
            prefs.dictate.customWords.asFlow().map {},
            prefs.dictate.wearStandaloneEnabled.asFlow().map {},
            prefs.dictate.hapticFeedback.asFlow().map {},
            prefs.dictate.requestTimeout.asFlow().map {},
            // The standalone rewording chain.
            prefs.dictate.rewordingProviderId.asFlow().map {},
            prefs.dictate.rewordingEnabled.asFlow().map {},
            prefs.dictate.wearAutoRewordingEnabled.asFlow().map {},
            prefs.dictate.autoFormattingEnabled.asFlow().map {},
            prefs.dictate.systemPromptSelection.asFlow().map {},
            prefs.dictate.systemPromptCustom.asFlow().map {},
            // The reasoning setting lives in the account since 2026-11-04, so providerAccounts above covers it.
            // The automatic prompts, with their own reasoning level, live in prompts.db.
            PromptsDatabaseHelper.getInstance(context).revision.map {},
        ).debounce(500L).collectIn(scope) {
            // Says only that it happened.
            runCatching { publish(context) }
                .onSuccess { Log.i(TAG, "settings: republished after a change") }
                .onFailure { Log.w(TAG, "settings: republish after a change failed", it) }
        }
    }

    private const val TAG = "DictateWear"
}
