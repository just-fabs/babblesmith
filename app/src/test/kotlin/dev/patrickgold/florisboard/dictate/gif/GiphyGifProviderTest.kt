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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class GiphyGifProviderTest {
    private fun provider(filter: GifContentFilter = GifContentFilter.HIGH, language: String = "de") =
        GiphyGifProvider({ "key" }, { filter }, { language })

    private fun image(url: String, webp: String? = null) =
        """{"url":"$url","width":"200","height":"113"${webp?.let { ""","webp":"$it"""" }.orEmpty()}}"""

    private fun body(images: String, total: Int = 200, count: Int = 50, offset: Int = 0) =
        """{"data":[{"type":"gif","id":"abc","title":"Hallo","images":{$images}}],""" +
            """"pagination":{"total_count":$total,"count":$count,"offset":$offset},"meta":{"status":200}}"""

    @Test
    fun `a search asks for the page, the rating and the language`() {
        val url = provider(GifContentFilter.OFF).url("key", page = 2, query = "guten morgen & mehr")
        assertEquals("/v1/gifs/search", url.encodedPath)
        assertEquals("guten morgen & mehr", url.queryParameter("q"))
        assertEquals("50", url.queryParameter("offset"))
        assertEquals("r", url.queryParameter("rating"))
        assertEquals("de", url.queryParameter("lang"))
        assertNull(url.queryParameter("customer_id"))
    }

    @Test
    fun `trending has no query and a long query is cut to what GIPHY takes`() {
        val trending = provider().url("key", page = 1, query = null)
        assertEquals("/v1/gifs/trending", trending.encodedPath)
        assertEquals("0", trending.queryParameter("offset"))
        assertNull(trending.queryParameter("q"))
        assertEquals(50, provider().url("key", 1, "x".repeat(80)).queryParameter("q")?.length)
    }

    @Test
    fun `each safe search level has its own rating, the strictest by default`() {
        assertEquals(listOf("r", "pg-13", "pg", "g"), GifContentFilter.entries.map { GiphyGifProvider.rating(it) })
        assertEquals("g", GiphyGifProvider({ "key" }).url("key", 1, null).queryParameter("rating"))
    }

    @Test
    fun `a small preview is shown and a GIF of moderate size is sent`() {
        val images = """"original":${image("o.gif")},"downsized_medium":${image("m.gif")},""" +
            """"fixed_width":${image("p.gif", "p.webp")},"looping":{"mp4":"x.mp4"}"""
        val item = GiphyGifProvider.parse(body(images), page = 1, searching = true).items.single()
        assertEquals(GifItem("abc", "Hallo", "p.webp", "m.gif", 200, 113, GifSource.GIPHY), item)
    }

    @Test
    fun `an item without a usable picture is left out`() {
        val images = """"fixed_width":{"url":"","webp":"","width":"","height":""}"""
        assertEquals(emptyList(), GiphyGifProvider.parse(body(images), page = 1, searching = true).items)
    }

    @Test
    fun `there is a next page until the results or GIPHY's own limit run out`() {
        fun next(page: Int, total: Int, searching: Boolean) = GiphyGifProvider.parse(
            body("", total = total, offset = (page - 1) * 50), page, searching,
        ).hasNext
        assertTrue(next(page = 1, total = 51, searching = true))
        assertFalse(next(page = 1, total = 50, searching = true))
        assertTrue(next(page = 9, total = 9000, searching = false))
        assertFalse(next(page = 10, total = 9000, searching = false))
        assertTrue(next(page = 10, total = 9000, searching = true))
    }

    @Test
    fun `the picked service counts only while it has a key`() {
        val both = GifSource.entries
        assertEquals(GifSource.GIPHY, activeGifSource(GifSource.GIPHY, both))
        assertEquals(GifSource.KLIPY, activeGifSource(GifSource.GIPHY, listOf(GifSource.KLIPY)))
        assertEquals(GifSource.GIPHY, activeGifSource(GifSource.KLIPY, listOf(GifSource.GIPHY)))
        assertNull(activeGifSource(GifSource.KLIPY, emptyList()))
    }

    /** Histories written before there was a second service carry no source. */
    @Test
    fun `an older history entry is a KLIPY one`() {
        val old = """{"id":"a","title":null,"previewUrl":"p","fullGifUrl":"f","width":1,"height":1}"""
        assertEquals(GifSource.KLIPY, Json.decodeFromString<GifItem>(old).source)
    }
}
