/*
 * Copyright (C) 2026 FabsCGN (fabs-pad)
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The colour pairs of the "add to dictionary?" question (E8) in the two bundled standard themes, held
 * to the UX-Spec's 4.5 : 1. The pairs mirror the `var(...)` names in `FlorisImeThemeBaseStyle`
 * (SmartbarAskAddYes / SmartbarAskAddQuestion); change one place, change the other.
 *
 * Measured against the bundled palette, i.e. without a user-picked accent.
 */
class DictionaryPromptContrastTest : FunSpec({
    val themeDir: File = run {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val suffix = "src/main/assets/ime/theme/org.florisboard.themes"
        var found: File? = null
        while (dir != null && found == null) {
            found = File(dir, "app/$suffix").takeIf { it.isDirectory }
                ?: File(dir, suffix).takeIf { it.isDirectory }
            dir = dir.parentFile
        }
        found ?: error("theme assets not found from ${System.getProperty("user.dir")}")
    }
    fun defines(id: String): Map<String, String> =
        Json.parseToJsonElement(File(themeDir, "stylesheets/$id.json").readText())
            .jsonObject.getValue("@defines").jsonObject
            .mapValues { it.value.jsonPrimitive.content }

    val themes = listOf("floris_day", "floris_night")

    context("\"Add\" label on its pill: --on-surface on --primary-variant") {
        withData(themes) { id ->
            val d = defines(id)
            val ratio = contrast(d.getValue("--primary-variant"), d.getValue("--on-surface"))
            println("DictionaryPromptContrast $id pill = $ratio")
            ratio.shouldBeGreaterThanOrEqual(4.5)
        }
    }
    context("question line: --on-surface-variant on --background") {
        withData(themes) { id ->
            val d = defines(id)
            val ratio = contrast(d.getValue("--background"), d.getValue("--on-surface-variant"))
            println("DictionaryPromptContrast $id question = $ratio")
            ratio.shouldBeGreaterThanOrEqual(4.5)
        }
    }
})

private fun channel(v: Int): Double {
    val c = v / 255.0
    return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

private fun luminance(hex: String): Double {
    val rgb = hex.removePrefix("#")
    require(rgb.length == 6) { "opaque #rrggbb expected, got $hex" }
    val r = rgb.substring(0, 2).toInt(16)
    val g = rgb.substring(2, 4).toInt(16)
    val b = rgb.substring(4, 6).toInt(16)
    return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
}

private fun contrast(a: String, b: String): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}
