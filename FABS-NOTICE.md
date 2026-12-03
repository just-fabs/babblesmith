# fabs-pad

fabs-pad — angepasste Fassung von Dictate Keyboard. Autor dieser Fassung: Fabian Schmidt (GitHub: FabsCGN).

## Original

- **Dictate Keyboard** von DevEmperor (Jannis Zahn), Apache-2.0: https://github.com/DevEmperor/DictateKeyboard
- Dictate Keyboard basiert auf **FlorisBoard** von Patrick Goldinger und den FlorisBoard-Mitwirkenden, Apache-2.0: https://github.com/florisboard/florisboard

## Änderungen in dieser Fassung (2026)

- Dictate Cloud (Guthaben-Server des Originals, Kauf über Google Play, Billing-Bibliothek) entfernt.
- Umbenannt in „fabs-pad“, applicationId `de.fabs.pad`, Version `6.4.0-fabs1`.
- Spenden-/Bewertungs-Links des Originals entfernt; Hinweis auf Autor und Original in der Über-Ansicht.
- Wörterbuch-Abfrage (6.4.0-fabs6): Nimmst du eine Autokorrektur zurück, fragt die Leiste „Ins Wörterbuch?“; abschaltbar unter Einstellungen → Benutzerwörterbücher.
- Wörterbuch-Abfrage folgt dem bearbeiteten Wort (6.4.0-fabs7): Löschst du in das Wort hinein, um es zu ändern, fragt die Leiste nach dem fertig getippten Wort statt nach dem alten; dieses Wort wird nicht autokorrigiert. Das gilt auch, wenn die Abfrage abgeschaltet ist (dann ohne Frage). Geändert: `DictionaryPromptTracker.kt`, `DictionaryPromptRework.kt` (neu), `NlpManager.kt`, `KeyboardManager.kt`, `DictationSink.kt`, `DictionaryPromptTrackerTest.kt`, `DictionaryPromptReworkTest.kt` (neu).
- Zählung zurücknehmen (6.4.0-fabs7): Nimmst du eine Autokorrektur zurück, zählt das Wort doppelt. Löschst du danach in dieses Wort hinein (nach dem Leerzeichen, das beim Zurücknehmen mit zurückkommt), wird die doppelte Zählung wieder abgezogen; frühere Sichtungen und von Hand eingetragene Wörter bleiben unberührt. Der Lern-Job wird im Tracker mitgeführt und verfällt mit dem nächsten fertigen Wort, Feld-/Sprachwechsel, angetipptem Vorschlag, Diktat oder einem Cursor-Sprung. Geändert: `LearnedWordWithdrawal.kt` (neu), `LearnedWords.kt`, `LearnedWordsStore.kt`, `NlpProviders.kt`, `LatinLanguageProvider.kt`, `NlpManager.kt`, `KeyboardManager.kt`, `LearnedWordWithdrawalTest.kt` (neu), `LearnedWordsDaoWithdrawTest.kt` (neu), `WordRunTest.kt`.
- Leertaste nach oben wischen übernimmt den ersten Vorschlag (fabs8): Neue Wisch-Aktion „Ersten Vorschlag übernehmen“, Standard für Leertaste nach oben (die Cursor-Bewegung bleibt wählbar). Übernommen wird das hervorgehobene Wort der Leiste, sonst das erste Wort, das nicht dem getippten entspricht; nie Zwischenablage, Emoji oder Summen. Wirkt wie ein Tipp auf den Vorschlag. Nichts passiert bei Auswahl, beim Cursor-Gleiten, im Passwortfeld, bei offener Wörterbuch-Frage, bei aufgeklappter Aktionen-Zeile, Layout „nur Aktionen“ oder ausgeschalteter Smartbar, bei einer Leiste, die nicht zum Text vor dem Cursor passt, und beim zweiten Wisch ohne neue Liste. Ist für die senkrechte Richtung eine Einmal-Aktion eingestellt, beginnt das seitliche Gleiten erst, wenn die Bewegung seitlich überwiegt, und endet mit der Aktion. Geändert: `SpaceGlide.kt`, `SpaceGlideAcrossTest.kt` (neu), `TextKeyboardLayout.kt`, `NlpManager.kt`, `AcceptFirstSuggestion.kt` (neu), `AcceptFirstSuggestionTest.kt` (neu), `SwipeAction.kt`, `KeyboardManager.kt`, `AppPrefs.kt`, `EnumDisplayEntries.kt`, `strings.xml` (en, de).
- Nur arm64 (fabs8, Entscheidung 03.12.2026): Die Release-APK enthält nur noch `arm64-v8a` (statt arm64-v8a, armeabi-v7a, x86_64). Geändert: `app/build.gradle.kts`, `tools/fetch-sherpa-onnx.sh`.
- Deutsche Wortfolgen fest in der APK (fabs8): `de_bigrams.txt` (150 000 Wortpaare) und `de_trigrams.txt` (100 000 Wortfolgen aus drei Wörtern) liegen unter `app/src/main/assets/ime/dict/`; kein Download mehr für Deutsch. Herkunft: unverändert die Release-Dateien `de_bigrams_150k.txt` (bigram-dicts-v1) und `de_trigrams_100k.txt` (trigram-dicts-v1) des Originals, erzeugt von `tools/glide-dict/generate_ngrams.py` aus dem Leipzig-Korpus `deu_news_2022_1M`. Lizenz der Daten: CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/), © Universität Leipzig / Sächsische Akademie der Wissenschaften / InfAI (Leipzig Corpora Collection, https://wortschatz-leipzig.de); zu nennen: D. Goldhahn, T. Eckart & U. Quasthoff (2012), „Building Large Monolingual Dictionaries at the Leipzig Corpora Collection: From 100 to 200 Languages“, LREC 2012. Geändert: `BigramCatalog.kt`, `TrigramCatalog.kt`, `BundledGermanNgramsTest.kt` (neu).

Original-Copyright, `LICENSE` und `NOTICE` bleiben unverändert erhalten (in `NOTICE` steht zusätzlich ein Absatz zur Änderung).
Geänderte Dateien tragen den Verlauf in der Git-Historie dieses Repositorys.
