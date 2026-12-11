/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.wear

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import dev.patrickgold.florisboard.dictate.sync.DictateWearProtocol
import kotlinx.coroutines.tasks.await

/** [WearDataChannel] on the Google Play services Wearable APIs. */
class PlayServicesWearChannel(context: Context) : WearDataChannel {
    private val appContext = context.applicationContext

    override suspend fun connectedNodeCount(): Int =
        Wearable.getNodeClient(appContext).connectedNodes.await().size

    override suspend fun putSettings(json: String, publishedAt: Long) {
        val request = PutDataMapRequest.create(DictateWearProtocol.PATH_SETTINGS).run {
            dataMap.putString(DictateWearProtocol.KEY_SETTINGS_JSON, json)
            // Vary a field every push so an identical payload still produces a DATA_CHANGED event on the
            // watch (used by the explicit re-request path).
            dataMap.putLong("published_at", publishedAt)
            asPutDataRequest().setUrgent()
        }
        Wearable.getDataClient(appContext).putDataItem(request).await()
    }

    override suspend fun deleteSettingsItems() {
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(DictateWearProtocol.PATH_SETTINGS).build()
        Wearable.getDataClient(appContext).deleteDataItems(uri).await()
    }
}
