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
- Leertaste nach oben wischen übernimmt den ersten Vorschlag (fabs8): Neue Wisch-Aktion „Ersten Vorschlag übernehmen“, Standard für Leertaste nach oben (die Cursor-Bewegung bleibt wählbar). Übernommen wird das hervorgehobene Wort der Leiste, sonst das erste Wort, das nicht dem getippten entspricht; nie Zwischenablage, Emoji oder Summen. Wirkt wie ein Tipp auf den Vorschlag. Geändert: `AcceptFirstSuggestion.kt` (neu), `AcceptFirstSuggestionTest.kt` (neu), `SwipeAction.kt`, `KeyboardManager.kt`, `AppPrefs.kt`, `EnumDisplayEntries.kt`, `strings.xml` (en, de).

Original-Copyright, `LICENSE` und `NOTICE` bleiben unverändert erhalten (in `NOTICE` steht zusätzlich ein Absatz zur Änderung).
Geänderte Dateien tragen den Verlauf in der Git-Historie dieses Repositorys.
