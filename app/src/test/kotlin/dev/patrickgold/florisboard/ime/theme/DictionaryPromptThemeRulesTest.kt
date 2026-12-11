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
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * A loaded theme consists of its JSON file alone; [FlorisImeThemeBaseStyle] is only the fallback for a theme
 * that failed to load. An element without a rule in the file merely inherits, so the "add to dictionary?"
 * question (E8) would lose its pills, its font sizes and its contrast fix on every bundled theme. Each of
 * the five elements the question draws therefore needs a rule in each of the bundled stylesheets.
 */
class DictionaryPromptThemeRulesTest : FunSpec({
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
    val elements = listOf(
        FlorisImeUi.SmartbarAskAddWord,
        FlorisImeUi.SmartbarAskAddQuestion,
        FlorisImeUi.SmartbarAskAddYes,
        FlorisImeUi.SmartbarAskAddNo,
        FlorisImeUi.SmartbarAskAddCheck,
    ).map { it.elementName }

    test("all 20 bundled stylesheets are covered") {
        stylesheets.size shouldBeGreaterThanOrEqual 20
    }

    context("every bundled stylesheet has a rule for each element of the dictionary question") {
        withData(nameFn = { "${it.parentFile.parentFile.name}/${it.name}" }, stylesheets) { file ->
            val keys = Json.parseToJsonElement(file.readText()).jsonObject.keys
            // A rule key is the element name, optionally followed by a selector such as `[code=10]` or `:pressed`.
            val missing = elements.filter { name ->
                keys.none { it == name || it.startsWith("$name[") || it.startsWith("$name:") }
            }
            missing.shouldBeEmpty()
        }
    }
})
