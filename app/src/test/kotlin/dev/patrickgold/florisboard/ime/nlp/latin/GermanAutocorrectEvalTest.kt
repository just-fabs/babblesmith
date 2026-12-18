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
 * Measuring stand for the German autocorrect (E13): how often does it fix a typo, how often does it
 * replace a word that was fine — at each of the three strictness levels. It measures and prints; it does
 * not set limits on what it measures (the assertions below are plausibility checks only).
 *
 * ### Real code, and what is not covered
 *
 * Everything that decides is the shipping code: [TouchBeamDecoder], [TouchScoring], [CorrectionReaders],
 * [AutoCommitGate], the provider's German restoration. The provider's `suggest()` cannot be called from a
 * JVM test (Android context), so [GermanEvalDecision.decide] repeats the few lines of glue it writes around
 * those calls. Not covered: bigram context (no previous word), the user and learned dictionary, a second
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
     * Three cases worked out by hand from the gate's own arithmetic, then compared with what the stand
     * says. A tap dead-centre on a horizontally adjacent key sits at squared distance 1.0 (key-width²)
     * from the intended key, nearest key 0.0, so the excess cost of reading it as the neighbour is 1.0.
     * The budget is `per-tap × letters`: CAUTIOUS 0.10, BALANCED 0.30, AGGRESSIVE 0.50.
     */
    private fun handChecks(d: GermanEvalDict) {
        fun taps(typed: String) = GermanEvalKeyboard.tapsFor(typed.lowercase())

        // 1. "Hsus" for "Haus": cost 1.0, four letters → budgets 0.4 / 1.2 / 2.0: only CAUTIOUS refuses.
        val haus = GermanEvalDecision.decide("Hsus", taps("Hsus"), d)
        // 2. "Tsg" for "Tag": cost 1.0, three letters → budgets 0.3 / 0.9 / 1.5: BALANCED just misses.
        val tag = GermanEvalDecision.decide("Tsg", taps("Tsg"), d)
        // 3. "Madchen": no tap evidence needed, the restoration runs first and wins at every level.
        val maedchen = GermanEvalDecision.decide("Madchen", taps("Madchen"), d)
        // 4. A word that is in the dictionary is never touched, whatever the level ("schon" is not "schön").
        val schon = GermanEvalDecision.decide("schon", taps("schon"), d)

        println()
        println("=== Gegenprobe von Hand ===")
        println("| getippt | gemeint | Kosten (Beam) | Buchstaben | CAUTIOUS | BALANCED | AGGRESSIVE |")
        println("|---|---|---|---|---|---|---|")
        for ((typed, meant, p) in listOf(
            Triple("Hsus", "Haus", haus), Triple("Tsg", "Tag", tag),
            Triple("Madchen", "Mädchen", maedchen), Triple("schon", "schon", schon),
        )) {
            println(
                "| $typed | $meant | ${p.topTouchCost} | ${p.tapCount} | " +
                    STRENGTHS.joinToString(" | ") { p.committed(it) ?: "—" } + " |",
            )
        }

        assertEquals(1.0f, haus.topTouchCost)
        assertEquals(null, haus.committed(AutoCorrectStrength.CAUTIOUS), "1.0 > 0.10 × 4")
        assertEquals("Haus", haus.committed(AutoCorrectStrength.BALANCED), "1.0 ≤ 0.30 × 4")
        assertEquals("Haus", haus.committed(AutoCorrectStrength.AGGRESSIVE), "1.0 ≤ 0.50 × 4")

        assertEquals(1.0f, tag.topTouchCost)
        assertEquals(null, tag.committed(AutoCorrectStrength.CAUTIOUS), "1.0 > 0.10 × 3")
        assertEquals(null, tag.committed(AutoCorrectStrength.BALANCED), "1.0 > 0.30 × 3 = 0.9")
        assertEquals("Tag", tag.committed(AutoCorrectStrength.AGGRESSIVE), "1.0 ≤ 0.50 × 3")

        for (s in STRENGTHS) assertEquals("Mädchen", maedchen.committed(s), "restoration wins at $s")
        for (s in STRENGTHS) assertEquals(null, schon.committed(s), "a dictionary word is never replaced")
        assertTrue(schon.offered.any { it == "schön" }, "…but the umlaut form is offered")
    }

    // ── The test ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun measureGermanAutocorrect() {
        val started = System.nanoTime()
        val entries = load()
        assertTrue(entries.size > 60_000, "de.json should be the shipped dictionary, got ${entries.size} words")

        handChecks(GermanEvalDict(entries))

        // The two seeds are independent; run side by side to stay inside the time budget.
        var b: Report? = null
        var failure: Throwable? = null
        val other = Thread { try { b = measure(SEED_B, entries) } catch (t: Throwable) { failure = t } }
        other.start()
        val a = measure(SEED_A, entries)
        val afterA = System.nanoTime()
        other.join()
        failure?.let { throw it }
        val b2 = b!!
        printReport("Messung Seed $SEED_A (Stufe $DEFAULT_STRENGTH ist der Standard)", a)
        printReport("Messung Seed $SEED_B (zweiter Lauf)", b2)
        printSpread(a, b2)
        println()
        println("Laufzeit: Seed A %.1f s, beide Seeds + Gegenprobe %.1f s".format((afterA - started) / 1e9, (System.nanoTime() - started) / 1e9))

        // Plausibility only — no limits on the measured values.
        for (report in listOf(a, b2)) {
            val fix = report.rows.filter { it.group == "muss korrigiert werden" }
            assertTrue(fix.all { it.n >= 1000 }, "every must-fix class needs at least 1000 cases")
            for (row in fix) assertEquals(row.n, row.a + row.b + row.c + row.d, "buckets add up: ${row.key}")
            // The gate only ever loosens from CAUTIOUS to AGGRESSIVE: swaps (right + wrong) cannot shrink.
            for (group in fix.groupBy { "${it.cls}|${it.weighting}" }.values) {
                val swaps = STRENGTHS.map { s -> group.first { it.strength == s }.let { it.a + it.b } }
                assertTrue(swaps.zipWithNext().all { (x, y) -> x <= y }, "swaps grow with strictness: ${group.first().key} $swaps")
            }
            val dictWords = report.rows.filter { it.cls.startsWith("(a)") }
            assertTrue(dictWords.isNotEmpty() && dictWords.all { it.b == 0 }, "a word of the dictionary is never replaced")
        }
    }
}
