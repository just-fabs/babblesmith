/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The classes around [PersonalTouch] need an Android context and cannot run on the JVM. What it learns and
 * when is tested in [PersonalTouchTest]; this reads the source to see that it is asked, and with what.
 */
class PersonalTouchWiringTest {

    private fun read(path: String): String = listOf("src", "app/src")
        .map { File("$it/main/kotlin/dev/patrickgold/florisboard/$path") }.first { it.isFile }.readText()
        .lineSequence().filterNot { it.trimStart().startsWith("//") }.joinToString(" ").replace(Regex("\\s+"), " ")

    private fun assertHas(source: String, vararg parts: String) {
        for (part in parts) assertEquals(1, source.split(part).size - 1, "expected exactly once: $part")
    }

    @Test
    fun `whether the word was typed and the session is incognito is passed on as it is`() {
        assertHas(
            read("ime/keyboard/KeyboardManager.kt"),
            "val wasTyped = TouchTrace.wasFullyTyped(word) ",
            " ) nlpManager.learnTapPositions(word, tapPoints, wasTyped) ",
        )
        assertHas(
            read("ime/nlp/NlpManager.kt"),
            "fun learnTapPositions(word: String, tapPoints: FloatArray?, wasTyped: Boolean) { " +
                "if (tapPoints == null) return " +
                "if (!PersonalTouch.mayLearn(wasTyped, isIncognito = keyboardManager.activeState.isIncognitoMode)) return ",
        )
    }

    @Test
    fun `the provider asks the dictionary and reads every tap through the model`() {
        val provider = read("ime/nlp/latin/LatinLanguageProvider.kt")
        assertHas(
            provider,
            "val isKnownWord = index.freq.containsKey(index.fold(word)) " +
                "withContext(Dispatchers.IO) { personalTouch.learn(drawn, word, points, isKnownWord) }",
            "KeyProximityInfo.snapshot()?.let { personalTouch.layoutFor(it) }",
        )
        assertEquals(3, provider.split("val layout = tapLayout()").size - 1)
    }

    @Test
    fun `the setting is what switches the model, and switching it off clears it once the settings are loaded`() {
        val app = read("FlorisApplication.kt")
        val clears = "prefs.correction.personalTouchModel.asFlow().collectIn(scope) { on -> " +
            "if (!on) personalTouch.value.clear() }"
        assertHas(app, "PersonalTouch(filesDir) { prefs.correction.personalTouchModel.get() }", clears)
        assertTrue(app.indexOf(clears) > app.indexOf("preferenceStoreLoaded.value = true"))
    }

    /** It is also the button that deletes what was learned, so autocorrect being off must not grey it out. */
    @Test
    fun `the switch can always be used`() {
        val screen = read("app/settings/typing/TypingScreen.kt")
        val start = screen.indexOf("SwitchPreference( prefs.correction.personalTouchModel,")
        assertTrue(start >= 0)
        assertFalse("enabledIf" in screen.substring(start, screen.indexOf("Preference(", start + 20)))
    }
}
