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

import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * GIFs from GIPHY (developers.giphy.com, read 2026-12-26) with the user's own key. A new key is a free "beta"
 * key with 100 requests an hour, hence the largest page it allows.
 *
 * No customer id is sent and no usage reported: both are optional and would only let GIPHY build a profile.
 */
class GiphyGifProvider(
    private val apiKeyProvider: () -> String,
    private val contentFilterProvider: () -> GifContentFilter = { GifContentFilter.HIGH },
    private val languageProvider: () -> String = { Locale.getDefault().language },
) : GifProvider {

    override val source = GifSource.GIPHY

    override val isConfigured: Boolean
        get() = apiKeyProvider().isNotBlank()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(30, TimeUnit.SECONDS)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun trending(page: Int): GifPage = fetch(page, query = null)

    override suspend fun search(query: String, page: Int): GifPage = fetch(page, query)

    override suspend fun registerShare(id: String) = Unit

    private suspend fun fetch(page: Int, query: String?): GifPage = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider()
        require(apiKey.isNotBlank()) { "GIPHY API key is not set" }
        val request = Request.Builder().url(url(apiKey, page, query)).build()
        client.newCall(request).execute().use { response ->
            // The messages stay free of the address, which carries the key.
            if (response.code == 429) throw GifRateLimitException("HTTP 429 from GIPHY")
            check(response.isSuccessful) { "HTTP ${response.code} from GIPHY" }
            parse(response.body?.string().orEmpty(), page, searching = query != null)
        }
    }

    internal fun url(apiKey: String, page: Int, query: String?): HttpUrl {
        val builder = "https://api.giphy.com/v1/gifs/${if (query == null) "trending" else "search"}".toHttpUrl()
            .newBuilder()
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("limit", PAGE_SIZE.toString())
            .addQueryParameter("offset", ((page - 1) * PAGE_SIZE).toString())
            .addQueryParameter("rating", rating(contentFilterProvider()))
        if (query != null) {
            builder.addQueryParameter("q", query.take(MAX_QUERY_LENGTH))
            val language = languageProvider()
            if (language.length == 2) builder.addQueryParameter("lang", language)
        }
        return builder.build()
    }

    internal companion object {
        const val PAGE_SIZE = 50
        private const val MAX_QUERY_LENGTH = 50
        private const val MAX_OFFSET_SEARCH = 4999
        private const val MAX_OFFSET_TRENDING = 499
        private val JSON = Json { ignoreUnknownKeys = true }

        /** `r` is as far as GIPHY goes: strong language and partial nudity, no pornography. */
        fun rating(filter: GifContentFilter): String = when (filter) {
            GifContentFilter.HIGH -> "g"
            GifContentFilter.MEDIUM -> "pg"
            GifContentFilter.LOW -> "pg-13"
            GifContentFilter.OFF -> "r"
        }

        fun parse(body: String, page: Int, searching: Boolean): GifPage {
            check(body.isNotBlank()) { "Empty response body from GIPHY" }
            val response = JSON.decodeFromString<GiphyResponse>(body)
            val nextOffset = page * PAGE_SIZE
            val pagination = response.pagination
            return GifPage(
                items = response.data.mapNotNull { it.toGifItem() },
                hasNext = pagination != null && pagination.count > 0 &&
                    pagination.offset + pagination.count < pagination.totalCount &&
                    nextOffset <= (if (searching) MAX_OFFSET_SEARCH else MAX_OFFSET_TRENDING),
            )
        }

        private fun GiphyItem.toGifItem(): GifItem? {
            if (id.isNullOrBlank()) return null
            val preview = images["fixed_width"]
            val previewUrl = preview?.webp.orBlankNull() ?: preview?.url.orBlankNull() ?: return null
            // At most 5 MB: the original can be many times that, and messengers refuse or shrink it.
            val full = FULL_RENDITIONS.firstNotNullOfOrNull { images[it]?.url.orBlankNull() } ?: return null
            return GifItem(
                id = id,
                title = title,
                previewUrl = previewUrl,
                fullGifUrl = full,
                width = preview?.width?.toIntOrNull() ?: 1,
                height = preview?.height?.toIntOrNull() ?: 1,
                source = GifSource.GIPHY,
            )
        }

        private val FULL_RENDITIONS = listOf("downsized_medium", "downsized", "original", "fixed_width")

        private fun String?.orBlankNull(): String? = this?.ifBlank { null }
    }
}

// --- GIPHY response DTOs (only the fields we use; numbers in `images` come as strings) ---------

@Serializable
private data class GiphyResponse(
    val data: List<GiphyItem> = emptyList(),
    val pagination: GiphyPagination? = null,
)

@Serializable
private data class GiphyPagination(
    @SerialName("total_count") val totalCount: Int = 0,
    val count: Int = 0,
    val offset: Int = 0,
)

@Serializable
private data class GiphyItem(
    val id: String? = null,
    val title: String? = null,
    val images: Map<String, GiphyImage> = emptyMap(),
)

@Serializable
private data class GiphyImage(
    val url: String? = null,
    val webp: String? = null,
    val width: String? = null,
    val height: String? = null,
)
