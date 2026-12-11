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
import androidx.compose.ui.graphics.toArgb
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.customWordList
import dev.patrickgold.florisboard.dictate.data.prompts.DictatePromptDefaults
import dev.patrickgold.florisboard.dictate.data.prompts.PromptsDatabaseHelper
import dev.patrickgold.florisboard.dictate.promptReasoningWire
import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.provider.chatModelFor
import dev.patrickgold.florisboard.dictate.rewordingReasoningWire
import dev.patrickgold.florisboard.dictate.sync.DictateSyncedSettings
import dev.patrickgold.florisboard.dictate.transcriptionReasoningWire
import dev.patrickgold.florisboard.dictate.transcriptionStylePrompt
import dev.patrickgold.florisboard.dictate.sync.DictateWearProtocol
import dev.patrickgold.florisboard.dictate.sync.SyncedPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Translates the phone's live Dictate settings into the [DictateSyncedSettings] snapshot pushed to the
 * watch (#106). Mirrors the active-account resolution in `DictateController` (transcriptionProviderId ->
 * keyring account -> registry preset) but only exposes what the watch needs.
 *
 * The watch tethers through the phone. API keys are NOT part of the snapshot (Babblesmith, E4), so a watch
 * cannot transcribe on its own. The phone accent color is shipped so the watch UI matches.
 */
object PhoneWearSettingsResolver {

    suspend fun resolve(context: Context, prefs: FlorisPreferenceModel): DictateSyncedSettings {
        val id = prefs.dictate.transcriptionProviderId.get()
        val account = prefs.dictate.providerAccounts.get().getOrEmpty(id)
        val preset = presetFor(account)

        val model = account.transcriptionModel.ifBlank { preset.defaultTranscriptionModel ?: "" }
        val baseUrl = if ((account.isCustom || preset.allowsCustomBaseUrl) && account.customBaseUrl.isNotBlank()) account.customBaseUrl else preset.baseUrl
        val language = prefs.dictate.activeInputLanguage.get().takeIf { it != DictateLanguages.DETECT }

        // Rewording config for the watch's standalone rewording chain (#130). Mirrors DictateController's
        // rewordingAccount()/rewordingApiKey()/systemPrompt() so the watch reproduces the phone exactly.
        val rewordingId = prefs.dictate.rewordingProviderId.get()
        val rewordingAccount = prefs.dictate.providerAccounts.get().getOrEmpty(rewordingId)
        val rewordingPreset = presetFor(rewordingAccount)
        val chatModel = chatModelFor(rewordingAccount, rewordingPreset)
        val rewordingBaseUrl = if ((rewordingAccount.isCustom || rewordingPreset.allowsCustomBaseUrl) && rewordingAccount.customBaseUrl.isNotBlank()) rewordingAccount.customBaseUrl else rewordingPreset.baseUrl
        val autoApply = withContext(Dispatchers.IO) {
            PromptsDatabaseHelper.getInstance(context).getAll()
                .filter { it.autoApply }
                .mapNotNull { p ->
                    p.prompt?.takeIf { it.isNotBlank() }?.let {
                        SyncedPrompt(
                            it, p.requiresSelection,
                            reasoningEffort = promptReasoningWire(rewordingAccount, rewordingPreset, chatModel, p),
                        )
                    }
                }
        }

        return DictateSyncedSettings(
            transcriptionProviderId = id,
            providerLabel = preset.displayName,
            transcriptionApi = preset.transcriptionApi,
            baseUrl = baseUrl,
            model = model,
            // Keys never travel to the watch (Babblesmith, E4): it dictates through the phone.
            apiKey = "",
            keySyncEnabled = false,
            language = language,
            languageName = DictateLanguages.englishNameFor(prefs.dictate.activeInputLanguage.get()),
            // The phone's own, so a standalone watch dictation biases recognition exactly like the phone.
            stylePrompt = transcriptionStylePrompt(prefs),
            customWords = customWordList(prefs),
            transcriptionReasoningEffort = transcriptionReasoningWire(account, preset, model),
            // The watch is a keyboard, so mirror the *keyboard* accent (theme.accentColor, set on the
            // Theme screen) — not the separate settings-app accent (other.accentColor) — so the watch
            // matches what the user actually sees on the phone keyboard.
            accentColorArgb = prefs.theme.accentColor.get().toArgb(),
            autoRewordingEnabled = prefs.dictate.wearAutoRewordingEnabled.get(),
            rewordingEnabled = prefs.dictate.rewordingEnabled.get(),
            autoFormattingEnabled = prefs.dictate.autoFormattingEnabled.get(),
            chatModel = chatModel,
            rewordingBaseUrl = rewordingBaseUrl,
            rewordingApiKey = "",
            rewordingApi = rewordingPreset.transcriptionApi,
            rewordingReasoningEffort = rewordingReasoningWire(rewordingAccount, rewordingPreset, chatModel),
            systemPrompt = systemPrompt(prefs),
            autoApplyPrompts = autoApply,
            hapticFeedback = prefs.dictate.hapticFeedback.get(),
            requestTimeoutSeconds = prefs.dictate.requestTimeout.get(),
            tetherProtocol = DictateWearProtocol.TETHER_PROTOCOL,
        )
    }

    /** The rewording system prompt (be-precise / custom), mirroring `DictateController.systemPrompt()`. */
    private fun systemPrompt(prefs: FlorisPreferenceModel): String? = when (prefs.dictate.systemPromptSelection.get()) {
        DictatePromptDefaults.SELECTION_PREDEFINED -> DictatePromptDefaults.REWORDING_BE_PRECISE
        DictatePromptDefaults.SELECTION_CUSTOM -> prefs.dictate.systemPromptCustom.get()
        else -> ""
    }.takeIf { it.isNotBlank() }

    private fun presetFor(account: ProviderAccount) = when {
        account.isCustom -> ProviderRegistry.custom(account.customBaseUrl, realtime = account.customRealtime)
        else -> ProviderRegistry.byId(account.providerId) ?: ProviderRegistry.OPENAI
    }

}

