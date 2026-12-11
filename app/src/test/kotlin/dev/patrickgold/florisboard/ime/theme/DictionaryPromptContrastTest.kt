/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.theme

import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The colour pairs of the "add to dictionary?" question (E8), read from the rules that are actually in
 * the bundled stylesheets, held to the UX-Spec's 4.5 : 1 for floris_day and floris_night. Every other theme
 * is measured and printed (`DictionaryPromptContrast <theme> ...`) so a low value is visible in the log,
 * but not asserted: those themes are the theme authors' own palettes.
 *
 * The values are the ones Snygg would draw with the default accent, not the raw file values: for a theme
 * with a static `--primary` Snygg replaces `--primary` by the accent, `--on-primary` by black or white,
 * and `--primary-variant` by the accent x 0.62 (SnyggTheme.compileFrom). Themes with dynamic (Material You)
 * colours cannot be resolved without a device and are reported as such. Translucent colours (the glass
 * themes) are composited on black and on white, the worse of the two counts, since the wallpaper is unknown.
 */
class DictionaryPromptContrastTest : FunSpec({
    val themeDir: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val suffix = "src/main/assets/ime/theme"
        var found: File? = null
        while (dir != null && found == null) {
            found = File(dir, "app/$suffix").takeIf { it.isDirectory }
                ?: File(dir, suffix).takeIf { it.isDirectory }
            dir = dir.parentFile
        }
        found ?: error("theme assets not found from ${System.getProperty("user.dir")}")
    }
    val stylesheets = themeDir.listFiles()!!.filter { it.isDirectory }.sortedBy { it.name }
        .flatMap { ext -> File(ext, "stylesheets").listFiles()!!.sortedBy { it.name }.toList() }

    class Measured(val values: Map<String, Double?>)

    fun measure(file: File): Measured {
        val root = Json.parseToJsonElement(file.readText()).jsonObject
        val defines = effectiveDefines(root.getValue("@defines").jsonObject)
        fun prop(element: String, property: String): String =
            root.getValue(element).jsonObject.getValue(property).jsonPrimitive.content
        fun ratio(fg: String, bg: String): Double? = contrastOf(resolve(fg, defines), resolve(bg, defines))
        val strip = "var(--background)"
        return Measured(
            linkedMapOf(
                "yes" to ratio(prop("smartbar-ask-add-yes", "foreground"), prop("smartbar-ask-add-yes", "background")),
                "no" to ratio(prop("smartbar-ask-add-no", "foreground"), prop("smartbar-ask-add-no", "background")),
                "question" to ratio(prop("smartbar-ask-add-question", "foreground"), strip),
                "word" to ratio(prop("smartbar-ask-add-word", "foreground"), strip),
                "check" to ratio(prop("smartbar-ask-add-check", "foreground"), strip),
            ),
        )
    }

    context("all themes: measured values, printed") {
        withData(nameFn = { it.nameWithoutExtension }, stylesheets) { file ->
            val m = measure(file).values
            val line = m.entries.joinToString(" ") { (k, v) -> "$k=${v?.let { "%.2f".format(it) } ?: "unresolved"}" }
            val below = m.filter { (k, v) -> k != "check" && v != null && v < 4.5 }.keys
            println("DictionaryPromptContrast ${file.nameWithoutExtension} $line" +
                if (below.isNotEmpty()) " BELOW-4.5=$below" else "")
        }
    }

    context("floris_day and floris_night: pill labels and question >= 4.5 : 1") {
        withData(listOf("floris_day", "floris_night")) { id ->
            val m = measure(stylesheets.first { it.nameWithoutExtension == id }).values
            for (key in listOf("yes", "no", "question")) {
                val r = m.getValue(key) ?: error("$id/$key could not be resolved")
                println("DictionaryPromptContrast $id $key = $r")
                r.shouldBeGreaterThanOrEqual(4.5)
            }
            // The check mark is an icon: 3 : 1 is the bar.
            (m.getValue("check") ?: error("$id/check could not be resolved")).shouldBeGreaterThanOrEqual(3.0)
        }
    }
})

/** The accent a fresh install has (AppPrefs `theme.accentColor`). */
private val DEFAULT_ACCENT = intArrayOf(0x30, 0xB7, 0xE6)

private fun effectiveDefines(raw: JsonObject): Map<String, String> {
    val d = raw.mapValues { it.value.jsonPrimitive.content }.toMutableMap()
    if (d["--primary"]?.startsWith("#") == true) {
        d["--primary"] = hex(DEFAULT_ACCENT)
        // SnyggTheme.onColorFor: black only for a very light accent.
        d["--on-primary"] = if (luminance(DEFAULT_ACCENT.map { it.toDouble() }) > 0.7) "#000000" else "#ffffff"
    }
    if (d["--primary-variant"]?.startsWith("#") == true) {
        d["--primary-variant"] = hex(DEFAULT_ACCENT.map { Math.round(it * 0.62).toInt() }.toIntArray())
    }
    return d
}

private fun hex(c: IntArray) = "#%02x%02x%02x".format(c[0], c[1], c[2])

/** Follows `var(--x)` and returns an RGBA colour, or null for anything that needs a device (dynamic colours). */
private fun resolve(value: String, defines: Map<String, String>): DoubleArray? {
    var v = value.trim()
    var depth = 0
    while (v.startsWith("var(") && depth++ < 8) {
        v = defines[v.removePrefix("var(").removeSuffix(")").trim()]?.trim() ?: return null
    }
    return parseColor(v)
}

private fun parseColor(v: String): DoubleArray? {
    if (v.startsWith("#")) {
        val h = v.removePrefix("#")
        if (h.length != 6 && h.length != 8) return null
        val n = (0 until h.length / 2).map { h.substring(it * 2, it * 2 + 2).toInt(16).toDouble() }
        return doubleArrayOf(n[0], n[1], n[2], if (n.size == 4) n[3] / 255.0 else 1.0)
    }
    if (v.startsWith("rgb")) {
        val p = v.substringAfter("(").substringBefore(")").split(",").map { it.trim().toDouble() }
        return doubleArrayOf(p[0], p[1], p[2], p.getOrElse(3) { 1.0 })
    }
    return null
}

private fun channel(v: Double): Double {
    val c = v / 255.0
    return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

private fun luminance(rgb: List<Double>) = 0.2126 * channel(rgb[0]) + 0.7152 * channel(rgb[1]) + 0.0722 * channel(rgb[2])

private fun over(c: DoubleArray, under: List<Double>) = List(3) { c[it] * c[3] + under[it] * (1 - c[3]) }

/** Contrast of [fg] on [bg]; translucent colours are tried over black and over white, the lower ratio wins. */
private fun contrastOf(fg: DoubleArray?, bg: DoubleArray?): Double? {
    if (fg == null || bg == null) return null
    val unders = if (fg[3] < 1.0 || bg[3] < 1.0) listOf(listOf(0.0, 0.0, 0.0), listOf(255.0, 255.0, 255.0)) else listOf(listOf(0.0, 0.0, 0.0))
    return unders.minOf { u ->
        val b = over(bg, u)
        val f = over(fg, b)
        val la = luminance(f)
        val lb = luminance(b)
        (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }
}
