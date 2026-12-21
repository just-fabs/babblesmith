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

import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Measuring stand **and guard** for the German autocorrect (E13): how often does it fix a typo, how often
 * does it replace a word that was fine — at each of the three strictness levels. It prints the full
 * tables and then holds the numbers to bands ([checkBands]); a change that makes the default level
 * worse than the bands allow turns this test red.
 *
 * ### Seeds and run time
 *
 * Both seeds ([SEED_A], [SEED_B]) are measured in every run, side by side on two threads.
 *
 * Decision of lead (21.12.2026, R17-S3 / E13-B1): the **hard damage limits** (hold-out uniform ≤ 8.0 %,
 * hold-out frequent ≤ 30 %, names ≤ 2 of 49, loanwords ≤ 3 of 54, compounds ≤ 0.3 %) hold as the **mean of
 * Seed A and Seed B** ([checkHardLimits]). A single draw moves by up to 3.9 percentage points on one
 * class, so a limit per seed would test the draw. A dictionary word is replaced 0 times on each seed.
 * The hit bands ([checkBands]) stay on Seed A. Not tested here, measured afterwards by the tester: on each
 * seed no more than +1.0 percentage point of damage over the old code (`a7d3052d`) on the same seed.
 * The constants are NOT re-tuned to push one seed below a limit.
 *
 * ### Real code, and what is not covered
 *
 * Everything that decides is the shipping code: [TouchBeamDecoder], [TouchScoring], [CorrectionReaders],
 * [AutoCommitDecision] (the very object `suggest()` calls), the provider's German restoration. The
 * provider's `suggest()` cannot be called from a JVM test (Android context), so
 * [GermanEvalDecision.decide] repeats the few lines of glue it writes around those calls. Not covered: bigram context (no previous word), the user and learned dictionary, a second
 * keyboard language, the lowercase-noun capitalisation block, Space handling in the editor, real fingers.
 *
 * ### Populations
 *
 *  - **must be fixed** — German words of `de.json` with one kind of slip each (see [MUST_FIX]);
 *  - **must not be touched** — correctly typed, dead-centre taps: dictionary words, and words the
 *    dictionary does not hold (a hold-out of it, compounds, names, English loanwords).
 *
 * Words are drawn twice: weighted by how common they are (what a person types) and uniformly.
 */
class GermanAutocorrectEvalTest {

    private companion object {
        const val SEED_A = 20261218L
        const val SEED_B = 20261219L

        /** Evaluated cases per must-fix class and weighting (cases that land on a real word do not count). */
        const val TARGET = 1000

        /** Correctly typed words per must-keep class. */
        const val KEEP_SAMPLE = 1500

        /** Disjoint 5 % parts of the dictionary taken out one after the other for the hold-out class. */
        const val HOLD_OUT_FOLDS = 5

        /**
         * The dictionary stores log counts on 128..255. A Zipf law (count ~ 1/rank) fitted to the shipped
         * file gives 11..14 e-folds between the commonest and the rarest word; 12 is used. An assumption,
         * stated here because the "frequency-weighted" figures depend on it.
         */
        const val WEIGHT_SPAN = 12.0

        val STRENGTHS = AutoCorrectStrength.entries

        /** The stored default (`AppPrefs.kt`). */
        val DEFAULT_STRENGTH = AutoCorrectStrength.BALANCED

        val MUST_FIX = listOf(
            "1 Nachbartaste" to { w: String, r: Random -> GermanEvalKeyboard.cleanSlip(w, r, 1) },
            "2 Nachbartasten" to { w: String, r: Random -> GermanEvalKeyboard.cleanSlip(w, r, 2) },
            "verrauscht (σ 0,55)" to { w: String, r: Random -> GermanEvalKeyboard.noisy(w, r, 0.55f) },
            "Buchstabendreher" to { w: String, r: Random -> GermanEvalKeyboard.transposition(w, r) },
            "Buchstabe fehlt" to { w: String, r: Random -> GermanEvalKeyboard.missing(w, r) },
            "Buchstabe doppelt" to { w: String, r: Random -> GermanEvalKeyboard.doubled(w, r) },
            "Umlaut/ß ohne Sonderzeichen" to { w: String, _: Random -> GermanEvalKeyboard.withoutUmlauts(w) },
        )

        // Fixed lists of generally known names and brands; none from anybody's private surroundings.
        val NAMES = listOf(
            "Wuppertal", "Bielefeld", "Paderborn", "Gütersloh", "Leverkusen", "Mönchengladbach", "Oberhausen",
            "Saarbrücken", "Heidelberg", "Konstanz", "Freiburg", "Kiel", "Rostock", "Flensburg", "Garmisch",
            "Sylt", "Usedom", "Teneriffa", "Mallorca", "Lissabon", "Kopenhagen", "Reykjavik", "Bratislava",
            "Ljubljana", "Tallinn", "Nairobi", "Marrakesch", "Kyoto", "Seoul", "Vancouver", "Tchibo", "Rewe",
            "Edeka", "Lidl", "Aldi", "Netflix", "Spotify", "Youtube", "Whatsapp", "Instagram", "Telegram",
            "Samsung", "Xiaomi", "Nokia", "Adidas", "Puma", "Ikea", "Haribo", "Nutella", "Lego", "Playmobil",
            "Siemens", "Bosch", "Miele", "Dyson", "Tesla", "Porsche", "Audi", "Skoda", "Mercedes", "Volkswagen",
            "Opel", "Paypal", "Amazon", "Ebay", "Zalando", "Dropbox", "Github", "Linux", "Android", "Lukas",
            "Sophie", "Maximilian", "Johanna", "Matthias", "Katharina", "Sebastian", "Annika", "Florian", "Jasmin",
            "Tobias", "Lena", "Jonas", "Hannah", "Moritz", "Franziska", "Leon", "Emilia", "Niklas", "Marlene",
        )

        val LOANWORDS = listOf(
            "Laptop", "Smartphone", "Podcast", "Newsletter", "Hashtag", "Meeting", "Deadline", "Feedback",
            "Workshop", "Download", "Upload", "Update", "Backup", "Cookie", "Browser", "Router", "Streaming",
            "Tablet", "Software", "Hardware", "Cloud", "Account", "Login", "Logout", "Chatbot", "Gadget",
            "Influencer", "Startup", "Shitstorm", "Burnout", "Lockdown", "Homeoffice", "Coworking",
            "Brainstorming", "Roadmap", "Sprint", "Stakeholder", "Workflow", "Dashboard", "Screenshot", "Selfie",
            "Emoji", "Gaming", "Gamer", "Streamer", "Trailer", "Blockbuster", "Cheeseburger", "Smoothie",
            "Cappuccino", "Brunch", "Catering", "Workout", "Coach", "Jogging", "Skateboard", "Snowboard",
            "Poster", "Cartoon", "Comic", "Thriller", "Sitcom", "Playlist", "Soundtrack", "Livestream", "Mindset",
            "Timing", "Layout", "Design", "Designer", "Branding", "Marketing", "Controlling", "Outsourcing",
            "Leasing", "Recycling", "Sponsoring", "Shopping", "Voucher", "downloaden", "uploaden", "chillen",
            "liken", "posten", "googeln", "skypen", "mailen", "faken", "stylen", "shoppen", "joggen", "bloggen",
            "chatten", "recyceln", "relaxen", "canceln", "checken", "pushen", "scrollen", "swipen", "hacken",
            "streamen", "booten", "tweeten", "timen",
        )
    }

    // ── Result bookkeeping ───────────────────────────────────────────────────────────────────────

    private class Row(
        val group: String,
        val cls: String,
        val weighting: String,
        val strength: AutoCorrectStrength,
        /** Cases evaluated (a real-word collision is not one of them). */
        val n: Int,
        /** Typos that landed on another real word and were therefore never a candidate for correction. */
        val realWord: Int,
        /** Must-fix: corrected to the intended word. Must-keep: left exactly as typed. */
        val a: Int,
        /** Must-fix: corrected to a wrong word. Must-keep: silently replaced. */
        val b: Int,
        /** Offered in the strip, not swapped in. */
        val c: Int,
        /** Not even offered. */
        val d: Int,
    ) {
        fun pct(x: Int) = if (n == 0) 0.0 else x * 100.0 / n
        val key get() = "$cls|$weighting|$strength"
    }

    private class Example(val typed: String, val result: String, val meant: String)

    private class Report(
        val rows: List<Row>,
        val examples: Map<String, List<Pair<Example, Int>>>,
        /** Class → why the default level did not end in a right correction (frequency-weighted draw). */
        val reasons: Map<String, Map<String, Int>>,
        val facts: List<String>,
        /** Class → length bucket → (cases, right) at the default level, frequency-weighted draw. */
        val byLength: Map<String, Map<String, Pair<Int, Int>>>,
    )

    // ── Sampling ─────────────────────────────────────────────────────────────────────────────────

    private class Pool(val words: List<String>, freq: (String) -> Int, weighted: Boolean) {
        private val cum = DoubleArray(words.size)

        init {
            var sum = 0.0
            words.forEachIndexed { i, w ->
                sum += if (weighted) exp(WEIGHT_SPAN * (freq(w) - 128) / 127.0) else 1.0
                cum[i] = sum
            }
        }

        fun draw(rng: Random): String {
            val x = rng.nextDouble() * cum.last()
            var lo = 0
            var hi = cum.size - 1
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (cum[mid] < x) lo = mid + 1 else hi = mid
            }
            return words[lo]
        }
    }

    private fun load(): Map<String, Int> = EvalKeyboard.readDict("de.json")

    // ── The measurement ──────────────────────────────────────────────────────────────────────────

    private fun measure(seed: Long, entries: Map<String, Int>): Report {
        val full = GermanEvalDict(entries)
        val rng = Random(seed)
        val rows = ArrayList<Row>()
        val examples = HashMap<String, MutableMap<Example, Int>>()
        val reasons = HashMap<String, MutableMap<String, Int>>()
        val byLength = HashMap<String, MutableMap<String, Pair<Int, Int>>>()

        fun why(cls: String, weighting: String, strength: AutoCorrectStrength, reason: String) {
            if (strength != DEFAULT_STRENGTH || weighting == "gleichverteilt") return
            reasons.getOrPut(cls) { HashMap() }.merge(reason, 1, Int::plus)
        }

        fun note(cls: String, weighting: String, strength: AutoCorrectStrength, ex: Example) {
            if (strength != DEFAULT_STRENGTH || weighting == "gleichverteilt") return
            val m = examples.getOrPut(cls) { HashMap() }
            val same = m.keys.firstOrNull { it.typed == ex.typed && it.result == ex.result && it.meant == ex.meant }
            if (same != null) m[same] = m.getValue(same) + 1 else m[ex] = 1
        }

        // --- must be fixed -------------------------------------------------------------------------
        val typeableWords = full.canonical.values.filter { GermanEvalKeyboard.typeable(it) }.sorted()
        val umlautWords = full.canonical.values
            .filter { w -> w.length >= 3 && w.any { it in "äöüßÄÖÜ" } && GermanEvalKeyboard.withoutUmlauts(w) != null }
            .sorted()
        for ((cls, gen) in MUST_FIX) {
            val source = if (cls.startsWith("Umlaut")) umlautWords else typeableWords
            for (weighting in listOf("häufig", "gleichverteilt")) {
                val pool = Pool(source, { full.freq[it.lowercase()] ?: 128 }, weighting == "häufig")
                var n = 0
                var real = 0
                var attempts = 0
                val counts = Array(STRENGTHS.size) { IntArray(4) }
                while (n < TARGET && attempts < TARGET * 20) {
                    attempts++
                    val word = pool.draw(rng)
                    val typing = gen(word, rng) ?: continue
                    val intended = word.lowercase()
                    val typedFold = typing.typed.lowercase()
                    if (typedFold == intended) continue
                    if (full.freq.containsKey(typedFold)) {
                        real++
                        continue
                    }
                    n++
                    val pending = GermanEvalDecision.decide(typing.typed, typing.taps, full)
                    STRENGTHS.forEachIndexed { si, strength ->
                        val committed = pending.committed(strength)
                        val slot = when {
                            committed != null && committed.lowercase() == intended -> 0
                            committed != null -> 1
                            pending.offered.any { it.lowercase() == intended } -> 2
                            else -> 3
                        }
                        counts[si][slot]++
                        if (strength == DEFAULT_STRENGTH && weighting == "häufig") {
                            val len = typing.typed.length
                            val bucket = when { len <= 3 -> "3 Buchstaben"; len == 4 -> "4"; len <= 6 -> "5–6"; else -> "7+" }
                            val m = byLength.getOrPut(cls) { LinkedHashMap() }
                            val old = m[bucket] ?: (0 to 0)
                            m[bucket] = (old.first + 1) to (old.second + if (slot == 0) 1 else 0)
                        }
                        if (slot == 1) {
                            why(cls, weighting, strength, "falsches Wort eingesetzt (Weg: ${pending.route})")
                        } else if (slot != 0) {
                            why(cls, weighting, strength, pending.whyNot(strength))
                        }
                        if (slot != 0) {
                            val shown = committed ?: if (slot == 2) "— (nur Vorschlag)" else "— (unverändert)"
                            note(cls, weighting, strength, Example(typing.typed, shown, word))
                        }
                    }
                }
                STRENGTHS.forEachIndexed { si, s ->
                    val c = counts[si]
                    rows.add(Row("muss korrigiert werden", cls, weighting, s, n, real, c[0], c[1], c[2], c[3]))
                }
            }
        }

        // --- must not be touched -------------------------------------------------------------------
        fun keepFolds(group: String, cls: String, weighting: String, parts: List<Pair<List<String>, GermanEvalDict>>) {
            val counts = Array(STRENGTHS.size) { IntArray(4) }
            val typed = parts.flatMap { it.first }
            for ((words, dict) in parts) for (word in words) {
                val t = GermanEvalKeyboard.correct(word)
                val pending = GermanEvalDecision.decide(t.typed, t.taps, dict)
                STRENGTHS.forEachIndexed { si, strength ->
                    val committed = pending.committed(strength)
                    val slot = when {
                        committed != null && committed.lowercase() != word.lowercase() -> 1
                        pending.offered.any { it.lowercase() != word.lowercase() } -> 2
                        else -> 0
                    }
                    counts[si][slot]++
                    if (slot == 1) {
                        note(cls, weighting, strength, Example(word, committed!!, word))
                        why(cls, weighting, strength, "ersetzt über ${pending.route}")
                    }
                }
            }
            STRENGTHS.forEachIndexed { si, s ->
                val c = counts[si]
                rows.add(Row(group, cls, weighting, s, typed.size, 0, c[0], c[1], c[2], 0))
            }
        }

        fun keep(group: String, cls: String, weighting: String, typed: List<String>, dict: GermanEvalDict) =
            keepFolds(group, cls, weighting, listOf(typed to dict))

        val inDictPool = typeableWords
        for (weighting in listOf("häufig", "gleichverteilt")) {
            val pool = Pool(inDictPool, { full.freq[it.lowercase()] ?: 128 }, weighting == "häufig")
            keep("darf nicht angefasst werden", "(a) Wort steht im Wörterbuch", weighting,
                List(KEEP_SAMPLE) { pool.draw(rng) }, full)
        }

        // (b1) hold-out: 5 % of the dictionary removed from what the code sees, then typed correctly. Five
        // disjoint 5 % folds, so that the frequency-weighted draw is not decided by the two or three
        // common words one single fold happens to lose.
        val shuffled = full.canonical.values.sorted().shuffled(Random(seed xor 0x5F5E100L))
        val foldSize = shuffled.size / 20
        var heldTotal = 0
        var heldTypeableTotal = 0
        for (weighting in listOf("häufig", "gleichverteilt")) {
            val parts = ArrayList<Pair<List<String>, GermanEvalDict>>()
            for (fold in 0 until HOLD_OUT_FOLDS) {
                val heldOut = shuffled.subList(fold * foldSize, (fold + 1) * foldSize).toSet()
                val reduced = GermanEvalDict(entries.filterKeys { it !in heldOut })
                val typeable = heldOut.filter { GermanEvalKeyboard.typeable(it) && !reduced.freq.containsKey(it.lowercase()) }.sorted()
                if (weighting == "häufig") {
                    heldTotal += heldOut.size
                    heldTypeableTotal += typeable.size
                }
                val pool = Pool(typeable, { full.freq[it.lowercase()] ?: 128 }, weighting == "häufig")
                parts.add(List(KEEP_SAMPLE / HOLD_OUT_FOLDS) { pool.draw(rng) } to reduced)
            }
            keepFolds("darf nicht angefasst werden", "(b1) Hold-out (5 % des Wörterbuchs entfernt, 5 Teilmengen)", weighting, parts)
        }

        // (b2) compounds: two nouns of the dictionary joined into one the dictionary does not hold.
        val nouns = typeableWords.filter { it.first().isUpperCase() && it.length in 3..9 && (full.freq[it.lowercase()] ?: 0) >= 150 }
        for (weighting in listOf("häufig", "gleichverteilt")) {
            val pool = Pool(nouns, { full.freq[it.lowercase()] ?: 128 }, weighting == "häufig")
            val compounds = ArrayList<String>()
            while (compounds.size < KEEP_SAMPLE) {
                val c = pool.draw(rng) + pool.draw(rng).lowercase()
                if (!full.freq.containsKey(c.lowercase()) && GermanEvalKeyboard.typeable(c)) compounds.add(c)
            }
            keep("darf nicht angefasst werden", "(b2) Kompositum aus zwei Wörterbuchwörtern", weighting, compounds, full)
        }

        // (b3) names, (b4) English loanwords: fixed lists, only those the dictionary does not hold.
        val names = NAMES.filter { !full.freq.containsKey(it.lowercase()) && GermanEvalKeyboard.typeable(it) }
        val loans = LOANWORDS.filter { !full.freq.containsKey(it.lowercase()) && GermanEvalKeyboard.typeable(it) }
        keep("darf nicht angefasst werden", "(b3) Eigennamen/Marken/Orte (${names.size} von ${NAMES.size} fehlen im Wörterbuch)",
            "feste Liste", names, full)
        keep("darf nicht angefasst werden", "(b4) englische Lehnwörter (${loans.size} von ${LOANWORDS.size} fehlen im Wörterbuch)",
            "feste Liste", loans, full)

        val top = examples.mapValues { (_, m) ->
            m.entries.sortedWith(
                compareByDescending<Map.Entry<Example, Int>> { it.value }
                    .thenByDescending { full.freq[it.key.meant.lowercase()] ?: 0 }
                    .thenBy { it.key.typed },
            ).take(15).map { it.key to it.value }
        }
        val eligible = full.freq.values.count { it >= AutoCommitGate.MIN_FREQ }
        val weights = full.freq.values.map { exp(WEIGHT_SPAN * (it - 128) / 127.0) }
        val facts = listOf(
            "Wörterbuch: ${full.freq.size} Wörter, davon mit Häufigkeit ≥ MIN_FREQ ${AutoCommitGate.MIN_FREQ}: " +
                "$eligible (%.1f %%); Anteil am häufigkeitsgewichteten Wortschatz: %.1f %%".format(
                    eligible * 100.0 / full.freq.size,
                    full.freq.values.zip(weights).filter { it.first >= AutoCommitGate.MIN_FREQ }.sumOf { it.second } * 100.0 / weights.sum(),
                ),
            "Hold-out: $HOLD_OUT_FOLDS Teilmengen zu je ${foldSize} Wörtern (zusammen $heldTotal), davon tippbar im Layout und danach unbekannt: $heldTypeableTotal",
        )
        return Report(rows, top, reasons, facts, byLength)
    }

    // ── Output ───────────────────────────────────────────────────────────────────────────────────

    private fun printReport(title: String, r: Report) {
        println()
        println("=== $title ===")
        for (group in listOf("muss korrigiert werden", "darf nicht angefasst werden")) {
            println()
            println("--- $group ---")
            if (group.startsWith("muss")) {
                println("| Klasse | Gewichtung | Stufe | n | echtes Wort* | richtig korrigiert | falsches Wort | nur Vorschlag | unverändert, nicht angeboten |")
            } else {
                println("| Klasse | Gewichtung | Stufe | n | unverändert | fälschlich ersetzt | nur Vorschlag (Strip) |")
            }
            println(if (group.startsWith("muss")) "|---|---|---|---|---|---|---|---|---|" else "|---|---|---|---|---|---|---|")
            for (row in r.rows.filter { it.group == group }) {
                val star = if (row.strength == DEFAULT_STRENGTH) " (Standard)" else ""
                if (group.startsWith("muss")) {
                    println(
                        "| ${row.cls} | ${row.weighting} | ${row.strength}$star | ${row.n} | ${row.realWord} | " +
                            "%.1f %% | %.1f %% | %.1f %% | %.1f %% |".format(row.pct(row.a), row.pct(row.b), row.pct(row.c), row.pct(row.d)),
                    )
                } else {
                    println(
                        "| ${row.cls} | ${row.weighting} | ${row.strength}$star | ${row.n} | " +
                            "%.2f %% | %.2f %% | %.2f %% |".format(row.pct(row.a), row.pct(row.b), row.pct(row.c)),
                    )
                }
            }
        }
        println()
        println("* echtes Wort: Tippfehler, der zufällig ein anderes Wörterbuchwort ergibt (zusätzlich zu n, nicht in den Prozenten)")
        println()
        println("--- richtig korrigiert nach Länge des getippten Worts, Stufe $DEFAULT_STRENGTH, häufigkeitsgewichtet ---")
        println("| Klasse | 3 Buchstaben | 4 | 5–6 | 7+ |")
        println("|---|---|---|---|---|")
        for ((cls, m) in r.byLength.toSortedMap()) {
            println(
                "| $cls | " + listOf("3 Buchstaben", "4", "5–6", "7+").joinToString(" | ") { k ->
                    m[k]?.let { (n, ok) -> "%.1f %% (n=%d)".format(ok * 100.0 / n, n) } ?: "–"
                } + " |",
            )
        }
        println()
        println("--- Gründe, Stufe $DEFAULT_STRENGTH, häufigkeitsgewichtet ---")
        for ((cls, m) in r.reasons.toSortedMap()) {
            println("### $cls")
            for ((reason, count) in m.entries.sortedByDescending { it.value }) println("- $count × $reason")
        }
        println()
        r.facts.forEach { println(it) }
        println()
        println("--- Beispiele: Stufe $DEFAULT_STRENGTH, Wörter nach Häufigkeit gezogen; getippt → Ergebnis → gemeint (Anzahl) ---")
        for ((cls, list) in r.examples.toSortedMap()) {
            println("### $cls")
            println("| getippt | Ergebnis | gemeint | Anzahl |")
            println("|---|---|---|---|")
            for ((ex, count) in list) println("| ${ex.typed} | ${ex.result} | ${ex.meant} | $count |")
        }
    }

    private fun printSpread(a: Report, b: Report) {
        println()
        println("=== Streuung zwischen Seed $SEED_A und Seed $SEED_B (Prozentpunkte, |A − B|) ===")
        println("| Klasse | Gewichtung | Stufe | Δ richtig/unverändert | Δ falsch/ersetzt | Δ nur Vorschlag |")
        println("|---|---|---|---|---|---|")
        val byKey = b.rows.associateBy { it.key }
        var maxDelta = 0.0
        for (row in a.rows) {
            val o = byKey.getValue(row.key)
            val d0 = abs(row.pct(row.a) - o.pct(o.a))
            val d1 = abs(row.pct(row.b) - o.pct(o.b))
            val d2 = abs(row.pct(row.c) - o.pct(o.c))
            maxDelta = maxOf(maxDelta, d0, d1, d2)
            println("| ${row.cls} | ${row.weighting} | ${row.strength} | " + "%.2f | %.2f | %.2f |".format(d0, d1, d2))
        }
        println("größte Abweichung über alle Zeilen: %.2f Prozentpunkte".format(maxDelta))
    }

    // ── Hand checks ──────────────────────────────────────────────────────────────────────────────

    /**
     * Cases worked out by hand, then compared with what the stand says. A tap dead-centre on a
     * horizontally adjacent key sits at squared distance 1.0 (key-width²) from the intended key, nearest
     * key 0.0, so the excess cost of reading it as the neighbour is 1.0.
     *
     * Before E13 the budget was `per-tap × letters` alone (CAUTIOUS 0.10, BALANCED 0.30, AGGRESSIVE 0.50),
     * which refuses one slip in every three-letter word at BALANCED (1.0 > 0.9). The short words below are
     * the commonest words of the language with one neighbouring key hit.
     */
    private fun handChecks(d: GermanEvalDict) {
        fun taps(typed: String) = GermanEvalKeyboard.tapsFor(typed.lowercase())

        // "Hsus" for "Haus": cost 1.0, four letters.
        val haus = GermanEvalDecision.decide("Hsus", taps("Hsus"), d)
        // "Madchen": no tap evidence needed, the restoration runs first and wins at every level.
        val maedchen = GermanEvalDecision.decide("Madchen", taps("Madchen"), d)
        // A word that is in the dictionary is never touched, whatever the level ("schon" is not "schön").
        val schon = GermanEvalDecision.decide("schon", taps("schon"), d)
        val short = listOf("Ixh" to "Ich", "Sue" to "Sie", "Dss" to "Das", "Ust" to "Ist", "Ubd" to "Und", "Wif" to "Wir")
            .map { (typed, meant) -> Triple(typed, meant, GermanEvalDecision.decide(typed, taps(typed), d)) }

        println()
        println("=== Gegenprobe von Hand ===")
        println("| getippt | gemeint | Kosten (Beam) | Buchstaben | Vorsprung | CAUTIOUS | BALANCED | AGGRESSIVE |")
        println("|---|---|---|---|---|---|---|---|")
        for ((typed, meant, p) in listOf(Triple("Hsus", "Haus", haus), Triple("Madchen", "Mädchen", maedchen), Triple("schon", "schon", schon)) + short) {
            println(
                "| $typed | $meant | ${p.topTouchCost} | ${p.tapCount} | ${"%.1f".format(p.topMargin)} | " +
                    STRENGTHS.joinToString(" | ") { p.committed(it) ?: "—" } + " |",
            )
        }

        assertEquals(1.0f, haus.topTouchCost)
        assertEquals(null, haus.committed(AutoCorrectStrength.CAUTIOUS), "1.0 > 0.10 × 4")
        assertEquals("Haus", haus.committed(AutoCorrectStrength.AGGRESSIVE), "1.0 ≤ 0.50 × 4")
        for (s in STRENGTHS) assertEquals("Mädchen", maedchen.committed(s), "restoration wins at $s")
        for (s in STRENGTHS) assertEquals(null, schon.committed(s), "a dictionary word is never replaced")
        assertTrue(schon.offered.any { it == "schön" }, "…but the umlaut form is offered")

        // The point of the E13 budget: a short, very common word with one neighbouring key is fixed by
        // the default level (0 of 6 before).
        val fixed = short.filter { (_, meant, p) -> p.committed(DEFAULT_STRENGTH)?.lowercase() == meant.lowercase() }
        assertTrue(fixed.size >= HAND_SHORT_MIN, "BALANCED must fix at least $HAND_SHORT_MIN of ${short.size} short words, fixed ${fixed.map { it.first }}")
        for ((typed, _, p) in short) assertEquals(null, p.committed(AutoCorrectStrength.CAUTIOUS), "CAUTIOUS leaves $typed alone")
    }

    // ── Bands ────────────────────────────────────────────────────────────────────────────────────

    /** The commonest-word cases of [handChecks] that the default level has to fix. */
    private val HAND_SHORT_MIN = 4

    private fun row(r: Report, cls: String, weighting: String, strength: AutoCorrectStrength): Row =
        r.rows.single { it.cls.startsWith(cls) && it.weighting == weighting && it.strength == strength }

    private fun mean(r: Report, strength: AutoCorrectStrength, weighting: String = "häufig", pick: (Row) -> Double): Double =
        r.rows.filter { it.group == "muss korrigiert werden" && it.weighting == weighting && it.strength == strength }
            .map(pick).average()

    /**
     * The numbers the German autocorrect has to keep. Single classes (n = 1000 each) move by up to 3.9
     * percentage points with the draw, the seven-class means by less; the bands sit well away from the
     * measured value for that reason — and still well on the other side of what the earlier states
     * measured (the two left-hand columns), so that going back turns them red.
     *
     * | band (BALANCED, Seed A)                  | before E13 | after A | after B | measured | band    |
     * |------------------------------------------|-----------:|--------:|--------:|---------:|--------:|
     * | 1 neighbour key, right                   |     47.3 % |  70.1 % |  63.8 % |   66.4 % | ≥ 59 %  |
     * | 1 neighbour key, 3-letter words          |      0.0 % |  77.8 % |  71.5 % |   71.5 % | ≥ 50 %  |
     * | 2 neighbour keys, right                  |      8.3 % |  26.9 % |  27.2 % |   27.2 % | ≥ 15 %  |
     * | letter left out, right                   |     42.4 % |  42.4 % |  52.1 % |   52.1 % | ≥ 48 %  |
     * | swap, right                              |     39.3 % |  41.2 % |  77.5 % |   88.0 % | ≥ 45 %  |
     * | letter doubled, right                    |     80.9 % |  80.9 % |  79.6 % |   79.6 % | ≥ 75 %  |
     * | umlaut/ß, right (frequent)               |     75.7 % |  75.7 % |  75.7 % |   96.6 % | ≥ 85 %  |
     * | mean of 7 classes, right (frequent)      |     53.9 % |  60.1 % |  65.6 % |   71.2 % | ≥ 68 %  |
     * | mean of 7 classes, right (uniform)       |      6.9 % |       – |   7.1 % |   38.7 % | ≥ 20 %  |
     * | 1 neighbour key, wrong word              |      1.9 % |   0.8 % |   1.0 % |    1.0 % | ≤  5 %  |
     * | 2 neighbour keys, wrong word             |      5.2 % |   7.7 % |   7.4 % |    7.4 % | ≤ 10 %  |
     * | letter left out, wrong word              |     13.3 % |  14.4 % |   2.0 % |    2.0 % | ≤  7 %  |
     * | swap, wrong word                         |     12.3 % |  12.0 % |   0.6 % |    0.6 % | ≤  7 %  |
     * | letter doubled, wrong word               |      3.7 % |   2.0 % |   1.0 % |    1.0 % | ≤  5 %  |
     * | mean of 7 classes, wrong word (frequent) |      5.5 % |   5.5 % |   2.0 % |    2.0 % | ≤ 3,5 % |
     * | mean of 7 classes, wrong word (uniform)  |      1.6 % |       – |   0.7 % |    0.7 % | ≤  3 %  |
     *
     * "–": the uniform rows were not measured after Fix A alone.
     *
     * The bands are the lead's targets (left out ≥ 50 / ≤ 7, swap ≥ 45 / ≤ 7, mean wrong ≤ 3.5) where the
     * measured value leaves four points of room, and otherwise the measured value minus that room.
     * ABWEICHUNG vom Auftrag: letter left out, right: the target ≥ 50 % leaves 2.1 points of room, the band
     * is 48 %. Letter doubled, right: the target is ≥ 80 %, the measure 79.6 %, the band 75 %;
     * and its wrong word ≤ 2 would leave 1.0 points of room, the band is 5 %. Mean wrong ≤ 3.5: the band is the
     * target itself (3.5 %), measured 2.0 %, 1.5 points of room. 80.7 % for the doubled letter was within reach, with
     * 30.3 % of the held-out words replaced (limit 30): damage comes first. Seed B (control) measures
     * left out 53.4 / 1.4, swap 77.8 / 0.1, doubled 79.9 / 0.6, hold-out (frequent) 28.1 % (after B).
     *
     * Fix C: the bands are the lead's targets (uniform mean right ≥ 20, wrong ≤ 3.0, frequent mean wrong
     * ≤ 3.5, umlaut/ß ≥ 85). ABWEICHUNG vom Auftrag: the frequent mean right wanted "after B + 5" = 70.6 %
     * with four points of reserve; measured is 71.2 % (Seed B 71.0 %), reserve 0.6, band 68 %. More was
     * within reach with the umlaut restoration from 6 letters (71.4 %, measured on Seed A) and cost the
     * other way: hold-out (frequent) 27.6 % on Seed A and 29.4 % on Seed B against the limit of 30. Damage
     * comes first. Seed B (control, after C): mean right 71.0 / 38.9 (frequent / uniform), wrong 1.8 / 0.5,
     * hold-out 28.6 % (frequent) and 6.0 % (uniform).
     *
     * ABWEICHUNG vom Auftrag (deviation from the brief; R17-S4, figures at the state of Fix C, Seed A):
     * "1 Nachbartaste right ≥ 70" (the target of Fix A) is missed, measured 66.4 %, band 59 %. The "wrong"
     * bands for 1 and 2 Nachbartasten (5 and 10 %) lie above the targets 3.0 and 8.0 % (measured 1.0 and
     * 7.4 %); they follow the rule "reserve ≥ 4 points".
     *
     * Damage (a correctly typed word replaced): the dictionary's own words 0 % at every level and on both
     * seeds; the other limits are hard and are held as the mean of the two seeds in [checkHardLimits]
     * (BALANCED hold-out uniform ≤ 8 %, hold-out frequent ≤ 30 %, names ≤ 2 of 49, loanwords ≤ 3 of 54,
     * compounds frequent ≤ 0.3 %), not here.
     */
    private fun checkBands(r: Report, label: String): List<String> {
        val violations = ArrayList<String>()
        fun band(ok: Boolean, message: String) { if (!ok) violations.add(message) }
        val b = DEFAULT_STRENGTH
        fun pct(x: Row, f: (Row) -> Int) = x.pct(f(x))
        val one = row(r, "1 Nachbartaste", "häufig", b)
        val two = row(r, "2 Nachbartasten", "häufig", b)
        val three = r.byLength.getValue("1 Nachbartaste").getValue("3 Buchstaben").let { (n, ok) -> ok * 100.0 / n }
        val missing = row(r, "Buchstabe fehlt", "häufig", b)
        val swap = row(r, "Buchstabendreher", "häufig", b)
        val doubled = row(r, "Buchstabe doppelt", "häufig", b)
        val meanRight = mean(r, b) { it.pct(it.a) }
        val meanWrong = mean(r, b) { it.pct(it.b) }

        band(pct(one) { it.a } >= 59.0, "$label: 1 Nachbartaste richtig ${pct(one) { it.a }} % < 59 %")
        band(three >= 50.0, "$label: 3-Buchstaben-Wörter richtig $three % < 50 %")
        band(pct(two) { it.a } >= 15.0, "$label: 2 Nachbartasten richtig ${pct(two) { it.a }} % < 15 %")
        band(meanRight >= 60.0, "$label: Mittel richtig $meanRight % < 60 %")
        band(missing.pct(missing.a) >= 48.0, "$label: Buchstabe fehlt richtig ${missing.pct(missing.a)} % < 48 %")
        band(missing.pct(missing.b) <= 7.0, "$label: Buchstabe fehlt falsches Wort ${missing.pct(missing.b)} % > 7 %")
        band(swap.pct(swap.a) >= 45.0, "$label: Dreher richtig ${swap.pct(swap.a)} % < 45 %")
        band(swap.pct(swap.b) <= 7.0, "$label: Dreher falsches Wort ${swap.pct(swap.b)} % > 7 %")
        band(doubled.pct(doubled.a) >= 75.0, "$label: Buchstabe doppelt richtig ${doubled.pct(doubled.a)} % < 75 %")
        band(doubled.pct(doubled.b) <= 5.0, "$label: Buchstabe doppelt falsches Wort ${doubled.pct(doubled.b)} % > 5 %")
        band(pct(one) { it.b } <= 5.0, "$label: 1 Nachbartaste falsches Wort ${pct(one) { it.b }} % > 5 %")
        band(pct(two) { it.b } <= 10.0, "$label: 2 Nachbartasten falsches Wort ${pct(two) { it.b }} % > 10 %")
        band(meanWrong <= 3.5, "$label: Mittel falsches Wort $meanWrong % > 3,5 %")

        // Fix C: rare words (uniform draw) and the umlaut class.
        val meanRightUniform = mean(r, b, "gleichverteilt") { it.pct(it.a) }
        val meanWrongUniform = mean(r, b, "gleichverteilt") { it.pct(it.b) }
        val umlaut = row(r, "Umlaut/ß", "häufig", b)
        band(meanRightUniform >= 20.0, "$label: Mittel richtig, gleichverteilt $meanRightUniform % < 20 %")
        band(meanWrongUniform <= 3.0, "$label: Mittel falsches Wort, gleichverteilt $meanWrongUniform % > 3 %")
        band(meanRight >= 68.0, "$label: Mittel richtig, häufig $meanRight % < 68 %")
        band(umlaut.pct(umlaut.a) >= 85.0, "$label: Umlaut/ß richtig, häufig ${umlaut.pct(umlaut.a)} % < 85 %")

        // The other two levels keep their order and their promises.
        val wrongMean = STRENGTHS.map { s -> mean(r, s) { it.pct(it.b) } }
        val rightMean = STRENGTHS.map { s -> mean(r, s) { it.pct(it.a) } }
        band(
            STRENGTHS.indices.zipWithNext().all { (x, y) -> rightMean[x] + wrongMean[x] <= rightMean[y] + wrongMean[y] },
            "$label: richtig + falsch wächst mit der Stufe: $rightMean / $wrongMean",
        )
        band(wrongMean[2] <= 12.5, "$label: AGGRESSIVE Mittel falsches Wort ${wrongMean[2]} % > 12,5 %")
        band(wrongMean[0] <= wrongMean[1] + 1e-9, "$label: CAUTIOUS ersetzt nie öfter falsch als BALANCED")
        return violations.map { "Grenzen verletzt: $it" }
    }

    /**
     * The hard damage limits as the mean of both seeds (decision of lead, see the class comment). Counts of
     * names and loanwords are averaged as counts, percentages as percentages.
     */
    private fun checkHardLimits(a: Report, b: Report): List<String> {
        val violations = ArrayList<String>()
        val level = DEFAULT_STRENGTH
        for ((label, r) in listOf("Seed A" to a, "Seed B" to b)) for (s in STRENGTHS) for (w in listOf("häufig", "gleichverteilt")) {
            if (row(r, "(a)", w, s).b != 0) violations.add("$label: ein Wörterbuchwort wird ersetzt ($s, $w)")
        }
        fun of(r: Report, cls: String, weighting: String, f: (Row) -> Double) = f(row(r, cls, weighting, level))
        fun meanOf(cls: String, weighting: String, f: (Row) -> Double) =
            listOf(a, b).map { of(it, cls, weighting, f) }.average()
        val pctB = { x: Row -> x.pct(x.b) }
        val countB = { x: Row -> x.b.toDouble() }
        val uniform = meanOf("(b1)", "gleichverteilt", pctB)
        val frequent = meanOf("(b1)", "häufig", pctB)
        val names = meanOf("(b3)", "feste Liste", countB)
        val loans = meanOf("(b4)", "feste Liste", countB)
        val compounds = meanOf("(b2)", "häufig", pctB)
        println()
        println(
            "Harte Grenzen als Mittel aus Seed A und B ($level): Hold-out gleichverteilt %.2f %% (A %.2f, B %.2f), häufig %.2f %% (A %.2f, B %.2f), Namen %.1f (A %.0f, B %.0f), Lehnwörter %.1f (A %.0f, B %.0f), Komposita häufig %.2f %%".format(
                uniform, of(a, "(b1)", "gleichverteilt", pctB), of(b, "(b1)", "gleichverteilt", pctB),
                frequent, of(a, "(b1)", "häufig", pctB), of(b, "(b1)", "häufig", pctB),
                names, of(a, "(b3)", "feste Liste", countB), of(b, "(b3)", "feste Liste", countB),
                loans, of(a, "(b4)", "feste Liste", countB), of(b, "(b4)", "feste Liste", countB),
                compounds,
            ),
        )
        println(
            "Mittel der 7 Klassen ($level, häufig) Seed A: richtig %.2f %%, falsch %.2f %%; Seed B: richtig %.2f %%, falsch %.2f %%".format(
                mean(a, level) { it.pct(it.a) }, mean(a, level) { it.pct(it.b) },
                mean(b, level) { it.pct(it.a) }, mean(b, level) { it.pct(it.b) },
            ),
        )
        if (uniform > 8.0) violations.add("Hold-out gleichverteilt, Mittel A/B $uniform % > 8 %")
        if (frequent > 30.0) violations.add("Hold-out häufig, Mittel A/B $frequent % > 30 %")
        if (names > 2.0) violations.add("Namen ersetzt, Mittel A/B $names > 2")
        if (loans > 3.0) violations.add("Lehnwörter ersetzt, Mittel A/B $loans > 3")
        if (compounds > 0.3) violations.add("Komposita häufig, Mittel A/B $compounds % > 0,3 %")
        return violations.map { "Harte Grenzen verletzt: $it" }
    }

    // ── The test ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun measureGermanAutocorrect() {
        val started = System.nanoTime()
        val entries = load()
        assertTrue(entries.size > 60_000, "de.json should be the shipped dictionary, got ${entries.size} words")

        // The two seeds are independent; they run side by side.
        var b: Report? = null
        var failure: Throwable? = null
        val other = Thread { try { b = measure(SEED_B, entries) } catch (t: Throwable) { failure = t } }
        other.start()
        val a = measure(SEED_A, entries)
        val afterA = System.nanoTime()
        other.join()
        failure?.let { throw it }
        val b2 = checkNotNull(b) { "Seed B was not measured" }
        printReport("Messung Seed $SEED_A (Stufe $DEFAULT_STRENGTH ist der Standard)", a)
        printReport("Messung Seed $SEED_B (zweite Ziehung für die harten Grenzen)", b2)
        printSpread(a, b2)
        println()
        println("Laufzeit: Seed A %.1f s, gesamt mit Seed B %.1f s".format((afterA - started) / 1e9, (System.nanoTime() - started) / 1e9))

        for ((label, report) in listOf("Seed A" to a, "Seed B" to b2)) {
            val fix = report.rows.filter { it.group == "muss korrigiert werden" }
            assertTrue(fix.all { it.n >= 1000 }, "$label: every must-fix class needs at least 1000 cases")
            for (row in fix) assertEquals(row.n, row.a + row.b + row.c + row.d, "buckets add up: ${row.key}")
            // The gate only ever loosens from CAUTIOUS to AGGRESSIVE: swaps (right + wrong) cannot shrink.
            for (group in fix.groupBy { "${it.cls}|${it.weighting}" }.values) {
                val swaps = STRENGTHS.map { s -> group.first { it.strength == s }.let { it.a + it.b } }
                assertTrue(swaps.zipWithNext().all { (x, y) -> x <= y }, "$label: swaps grow with strictness: ${group.first().key} $swaps")
            }
        }
        // Hit bands on Seed A; hard damage limits as the mean of A and B.
        // checkHardLimits prints its figures first; both checks only collect, one assertion at the end, so a
        // red band does not hide the hard limits (or their printout).
        val violations = checkHardLimits(a, b2) + checkBands(a, "Seed A")
        assertTrue(violations.isEmpty(), "Grenzen verletzt:\n" + violations.joinToString("\n"))
        // Last, so that a red bands check is not hidden behind the hand-checked words.
        handChecks(GermanEvalDict(entries))
    }
}
