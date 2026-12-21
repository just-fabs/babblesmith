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

import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Scaffolding for [GermanAutocorrectEvalTest]: a German QWERTZ keyboard, the shipped `de.json` as the
 * provider's folded index, the ways a finger goes wrong, and [decide] — the decision `suggest()` takes
 * for an unknown word, assembled from the shipping parts (the silent-swap rule itself is
 * [AutoCommitDecision], called by `suggest()` as well).
 *
 * What is the product's own code here: [TouchBeamDecoder], [TouchScoring], [CorrectionReaders]
 * (byTouch, byString, merge, completions, withCompletions), [AutoCommitDecision], [LatinLanguageProvider
 * .isDictionaryJudgeable] and — through reflection on an instance allocated without a constructor —
 * the provider's private `germanSpellingVariants`. What is *not* the product's code is the glue that
 * `suggest()` writes inline around those calls (see [decide]); `LatinLanguageProvider` itself needs an
 * Android context (preferences, assets, subtype) and cannot be constructed on the JVM.
 */
internal object GermanEvalKeyboard {

    const val ROW_HEIGHT = 1.15f

    /**
     * `ime/keyboard/org.florisboard.layouts/layouts/characters/german.json`: 11 keys in the first two rows
     * (q…p ü / a…l ö ä), `y x c v b n m` in the third. All keys are equally wide, so rows one and two
     * start flush left; the third row starts after the shift key, assumed 1.5 key-widths wide.
     */
    val ROWS = listOf("qwertzuiopü" to 0.0f, "asdfghjklöä" to 0.0f, "yxcvbnm" to 1.5f)

    val layout: KeyProximityInfo.Layout = run {
        val codes = ArrayList<Int>()
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        ROWS.forEachIndexed { rowIndex, (row, offset) ->
            row.forEachIndexed { i, ch ->
                codes.add(ch.code)
                xs.add(offset + i)
                ys.add(rowIndex * ROW_HEIGHT)
            }
        }
        KeyProximityInfo.Layout(codes.toIntArray(), xs.toFloatArray(), ys.toFloatArray())
    }

    val centres: Map<Char, Pair<Float, Float>> = buildMap {
        ROWS.forEachIndexed { rowIndex, (row, offset) ->
            row.forEachIndexed { i, ch -> put(ch, (offset + i) to (rowIndex * ROW_HEIGHT)) }
        }
    }

    val neighbours: Map<Char, List<Char>> = centres.keys.associateWith { ch ->
        val (x, y) = centres.getValue(ch)
        centres.entries
            .filter { (other, p) ->
                other != ch && sqrt((p.first - x) * (p.first - x) + (p.second - y) * (p.second - y)) <= 1.3f
            }
            .map { it.key }
    }

    /** Key distance on this layout, the way `KeyProximityInfo.normSqDistance` reads the rendered one. */
    val sqDistance: (Char, Char) -> Float? = { a, b ->
        if (a == b) {
            0f
        } else {
            val ia = layout.indexOf(a)
            val ib = layout.indexOf(b)
            if (ia < 0 || ib < 0) null else layout.sqDistanceBetween(ia, ib)
        }
    }

    /** True when every letter of [word] has a key on the layout (ß, é, … have none). */
    fun typeable(word: String): Boolean = word.length >= 3 && word.lowercase().all { it in centres }

    fun tapsFor(lower: String): FloatArray {
        val out = FloatArray(lower.length * 2)
        lower.forEachIndexed { i, ch ->
            val (x, y) = centres.getValue(ch)
            out[i * 2] = x
            out[i * 2 + 1] = y
        }
        return out
    }

    /** A typed string and the taps behind it. */
    class Typing(val typed: String, val taps: FloatArray)

    /** The first letter keeps the capital the dictionary spelling had; the taps are on the same key anyway. */
    private fun withCase(original: String, lowerTyped: String): String =
        if (original.first().isUpperCase()) lowerTyped.replaceFirstChar { it.uppercaseChar() } else lowerTyped

    fun correct(word: String): Typing = Typing(word, tapsFor(word.lowercase()))

    /** The finger lands dead-centre on a neighbouring key, [slips] times. */
    fun cleanSlip(word: String, rng: Random, slips: Int): Typing? {
        val low = word.lowercase()
        if (!low.all { it in centres } || low.length < slips + 1) return null
        val chars = low.toCharArray()
        for (p in low.indices.shuffled(rng).take(slips)) {
            val options = neighbours[chars[p]].orEmpty()
            if (options.isEmpty()) return null
            chars[p] = options[rng.nextInt(options.size)]
        }
        val typed = String(chars)
        return if (typed == low) null else Typing(withCase(word, typed), tapsFor(typed))
    }

    /** Every tap scattered by up to [sigma] key-widths; the typed string is what the nearest keys give. */
    fun noisy(word: String, rng: Random, sigma: Float): Typing? {
        val low = word.lowercase()
        if (!low.all { it in centres }) return null
        val taps = FloatArray(low.length * 2)
        val typed = StringBuilder(low.length)
        low.forEachIndexed { i, ch ->
            val (cx, cy) = centres.getValue(ch)
            val x = cx + (rng.nextDouble() * 2 - 1).toFloat() * sigma
            val y = cy + (rng.nextDouble() * 2 - 1).toFloat() * sigma
            taps[i * 2] = x
            taps[i * 2 + 1] = y
            var best = ch
            var bestDist = Float.MAX_VALUE
            for ((c, p) in centres) {
                val d = (p.first - x) * (p.first - x) + (p.second - y) * (p.second - y)
                if (d < bestDist) {
                    bestDist = d
                    best = c
                }
            }
            typed.append(best)
        }
        val result = typed.toString()
        return if (result == low) null else Typing(withCase(word, result), taps)
    }

    fun transposition(word: String, rng: Random): Typing? {
        val low = word.lowercase()
        if (low.length < 4 || !low.all { it in centres }) return null
        val at = rng.nextInt(low.length - 1)
        if (low[at] == low[at + 1]) return null
        val chars = low.toCharArray()
        val t = chars[at]; chars[at] = chars[at + 1]; chars[at + 1] = t
        val typed = String(chars)
        return Typing(withCase(word, typed), tapsFor(typed))
    }

    /** A letter left out. Needs four letters so that the typo still has three. */
    fun missing(word: String, rng: Random): Typing? {
        val low = word.lowercase()
        if (low.length < 4 || !low.all { it in centres }) return null
        val at = rng.nextInt(low.length)
        val typed = low.removeRange(at, at + 1)
        return Typing(withCase(word, typed), tapsFor(typed))
    }

    /** A letter typed twice. */
    fun doubled(word: String, rng: Random): Typing? {
        val low = word.lowercase()
        if (!low.all { it in centres }) return null
        val at = rng.nextInt(low.length)
        val typed = low.substring(0, at + 1) + low.substring(at)
        return Typing(withCase(word, typed), tapsFor(typed))
    }

    /** ä ö ü → a o u and ß → ss: what is typed when the long-press is skipped. Null when nothing changes. */
    fun withoutUmlauts(word: String): Typing? {
        val low = word.lowercase()
        val typed = low.replace('ä', 'a').replace('ö', 'o').replace('ü', 'u').replace("ß", "ss")
        if (typed == low || !typed.all { it in centres }) return null
        return Typing(withCase(word, typed), tapsFor(typed))
    }
}

/** The shipped dictionary, indexed the way `LatinLanguageProvider.lowerIndexForLang` indexes it. */
internal class GermanEvalDict(entries: Map<String, Int>) {
    val freq = HashMap<String, Int>(entries.size * 2)
    val canonical = HashMap<String, String>(entries.size * 2)
    val alphabet = HashSet<Char>()
    val prefix: TouchBeamDecoder.PrefixIndex

    init {
        for ((word, f) in entries) {
            val key = word.lowercase()
            if ((freq[key] ?: -1) < f) {
                freq[key] = f
                canonical[key] = word
            }
            for (ch in key) if (DictFold.isWordChar(ch)) alphabet.add(ch)
        }
        alphabet.add('\'')
        val words = freq.keys.toTypedArray().apply { sort() }
        prefix = TouchBeamDecoder.PrefixIndex(words, IntArray(words.size) { freq.getValue(words[it]) })
    }
}

/** What the decision for one typed word comes to, before the strictness setting is applied. */
internal class GermanEvalPending(
    /** The word was a dictionary word (folded), so no spelling fix is attempted. */
    val known: Boolean,
    /** The umlaut/ß restoration's first spelling when it may be swapped in silently; wins over everything. */
    val restoration: String?,
    /** The silent swap candidate of the edit path (`corrections.first()`), already frequency-checked. */
    val lead: String?,
    /** The fixes the strip shows (restoration spellings first, then the correction offers). */
    val offered: List<String>,
    /** Which of `suggest()`'s rules decides, for the report. */
    val route: Route,
    val topTouchCost: Float?,
    val tapCount: Int,
    /** Inputs of [AutoCommitDecision.allowsSilentSwap] that do not depend on the strictness level. */
    val touchReadingPresent: Boolean,
    val hadCandidatesBefore: Boolean,
    val distance1Empty: Boolean,
    /** `corrections.first()` before the frequency floor, and its dictionary frequency. */
    val top: String?,
    val topFreq: Int,
    /** No default on purpose: an infinite margin is the unsafe side, so a caller must say it. */
    val topMargin: Double,
    val topKind: SlipKind,
) {
    enum class Route { KNOWN, RESTORATION, GATE, CLASSIC_LENGTH_CHANGE, CLASSIC_STRING, NO_READING }

    private fun touchMarginOrNull(): Double? = if (touchReadingPresent) topMargin else null

    /** Why [committed] is null although a fix was found, in the vocabulary of `suggest()`. */
    fun whyNot(strength: AutoCorrectStrength): String = when {
        known -> "Wort bekannt"
        top == null -> "kein Kandidat gefunden"
        !AutoCommitGate.frequentEnough(topFreq, tapCount, touchMarginOrNull(), topTouchCost, topKind, strength) ->
            "Kandidat seltener als die Schwelle (AutoCommitGate.minFreq, nur Vorschlag)"
        route == Route.GATE -> "Tap-Kosten über dem Budget der Stufe (AutoCommitGate)"
        route == Route.CLASSIC_LENGTH_CHANGE -> "Länge geändert + Tippfehler ist Wortanfang (hadCandidatesBefore)"
        route == Route.CLASSIC_STRING -> "ohne Beam: Wortanfang (hadCandidatesBefore) oder Abstand 2"
        else -> "sonst"
    }

    /** The word Space would put in place of the typed one, or null. */
    fun committed(strength: AutoCorrectStrength): String? {
        if (known && restoration == null) return null
        if (restoration != null) return restoration
        if (known) return null
        val l = lead ?: return null
        // The product's own decision (the same two calls `suggest()` makes), not a copy of it.
        val allow = AutoCommitDecision.allowsSilentSwap(
            autoCorrectOn = true, slotClaimed = false, touchReadingPresent = touchReadingPresent,
            topTouchCost = topTouchCost, tapCount = tapCount, leadFreq = topFreq, topMargin = topMargin,
            topKind = topKind,
            hadCandidatesBefore = hadCandidatesBefore,
            distance1Empty = distance1Empty, strength = strength,
        )
        val eligible = AutoCommitDecision.isEligible(
            allowSilentSwap = allow, isLeadCorrection = true, personalFixesEmpty = true, freq = topFreq,
            tapCount = tapCount, margin = touchMarginOrNull(), topTouchCost = topTouchCost, topKind = topKind, strength = strength,
        )
        return if (eligible) l else null
    }
}

internal object GermanEvalDecision {

    /** `NlpProviders.maxCandidates` is not reachable from here; the strip's size only caps completions. */
    const val MAX_CANDIDATES = 8

    private val germanVariants: (String) -> List<String> = run {
        // The provider's own German restoration is private and lives on an instance that needs an Android
        // context. Its body reads no field, so an instance allocated without running a constructor runs the
        // shipping code unchanged.
        val cls = LatinLanguageProvider::class.java
        val method = cls.getDeclaredMethod("germanSpellingVariants", String::class.java, Boolean::class.javaPrimitiveType)
        method.isAccessible = true
        val unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null)
        val instance = unsafe.javaClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, cls)
        val call: (String) -> List<String> = { word ->
            @Suppress("UNCHECKED_CAST")
            (method.invoke(instance, word, true) as List<String>)
        }
        call
    }

    /**
     * `suggest()` for [typed] with [taps], in German, with autocorrect on, no previous word (so no bigram
     * bonus), no user dictionary, no second language.
     *
     * [layout] and [sqDistance] default to the German QWERTZ keyboard; the English guard
     * (`EnglishAutocorrectGuardTest`) passes QWERTY and
     * switches the umlaut/ß restoration off ([germanRestoration] = false), as `suggest()` runs it for
     * German only.
     */
    fun decide(
        typed: String,
        taps: FloatArray,
        d: GermanEvalDict,
        layout: KeyProximityInfo.Layout = GermanEvalKeyboard.layout,
        sqDistance: (Char, Char) -> Float? = GermanEvalKeyboard.sqDistance,
        germanRestoration: Boolean = true,
    ): GermanEvalPending {
        val folded = typed.lowercase()
        val typedIsWord = d.freq.containsKey(folded)
        val offered = LinkedHashSet<String>()
        var outNonEmpty = false
        var restoration: String? = null

        // German umlaut / ß restoration (runs first; fills `out`, which silences the edit path).
        if (germanRestoration && typed.length >= 3) {
            val variants = germanVariants(typed).mapNotNull { v ->
                d.freq[v.lowercase()]?.let { f -> Triple(v, f, d.canonical[v.lowercase()] ?: v) }
            }
            if (variants.isNotEmpty()) {
                outNonEmpty = true
                val ranked = variants.sortedByDescending { (_, f, _) -> ln((f + 1).toDouble()) }
                ranked.forEachIndexed { i, (_, f, canonical) ->
                    offered.add(canonical)
                    if (i == 0 && !typedIsWord && f >= AutoCommitGate.minFreqForRestoration(typed.length, ranked.size == 1)) {
                        restoration = canonical
                    }
                }
            }
        }

        val mayCorrect = !typedIsWord && typed.length >= 3 && LatinLanguageProvider.isDictionaryJudgeable(typed)
        if (!mayCorrect) {
            return GermanEvalPending(
                known = typedIsWord, restoration = restoration, lead = null, offered = offered.toList(),
                route = if (restoration != null) GermanEvalPending.Route.RESTORATION else GermanEvalPending.Route.KNOWN,
                topTouchCost = null, tapCount = typed.length, touchReadingPresent = false,
                hadCandidatesBefore = false, distance1Empty = false,
                top = null, topFreq = 0, topMargin = Double.POSITIVE_INFINITY, topKind = SlipKind.NEIGHBOUR_KEYS,
            )
        }

        // Ordinary prefix completions of the typed word: any dictionary word that starts with it.
        if (d.prefix.rangeOf(folded) >= 0) outNonEmpty = true
        val hadCandidatesBefore = outNonEmpty

        val ctx: (String) -> Double = { 0.0 }
        val touchReading = CorrectionReaders.byTouch(
            points = taps, typed = typed, folded = folded, freq = d.freq, alphabet = d.alphabet,
            prefixIndex = d.prefix, layout = layout,
            maxCount = CorrectionReaders.MAX_CORRECTIONS, contextScore = ctx,
        )?.let { r -> CorrectionReaders.TouchReading(r.words.map { d.canonical[it] ?: it }, r.topCost, r.topMargin, r.topKind) }
        val stringReading = CorrectionReaders.byString(
            folded = folded, freq = d.freq, alphabet = d.alphabet, prefixIndex = d.prefix,
            sqDistance = sqDistance, contextScore = ctx, allowDistance2 = touchReading == null,
        )
        val corrections = CorrectionReaders.merge(
            touch = touchReading?.words.orEmpty(),
            text = stringReading.words.map { d.canonical[it] ?: it },
            maxCount = CorrectionReaders.MAX_CORRECTIONS,
        )
        val completions = run {
            val byTouch = CorrectionReaders.completionsByTouch(
                taps, typed, folded, d.prefix, layout, MAX_CANDIDATES, ctx,
            )
            val byString = CorrectionReaders.completionsByString(
                folded, d.prefix, d.alphabet, MAX_CANDIDATES, sqDistance, ctx,
            )
            CorrectionReaders.completions(byTouch, byString).map { d.canonical[it] ?: it }
        }
        val offers = CorrectionReaders.withCompletions(
            fixes = corrections, completions = completions, freqOf = { d.freq[it.lowercase()] ?: 0 },
        )
        offered.addAll(offers)

        val topTouchCost = touchReading?.topCost
        val slotClaimed = restoration != null
        val route = when {
            slotClaimed -> GermanEvalPending.Route.RESTORATION
            touchReading == null && corrections.isEmpty() -> GermanEvalPending.Route.NO_READING
            topTouchCost != null -> GermanEvalPending.Route.GATE
            touchReading != null -> GermanEvalPending.Route.CLASSIC_LENGTH_CHANGE
            else -> GermanEvalPending.Route.CLASSIC_STRING
        }
        val distance1Empty = stringReading.distance1Empty
        val lead = corrections.firstOrNull()
        return GermanEvalPending(
            known = false, restoration = restoration, lead = lead, offered = offered.toList(),
            route = route, topTouchCost = topTouchCost, tapCount = typed.length, touchReadingPresent = touchReading != null,
            hadCandidatesBefore = hadCandidatesBefore, distance1Empty = distance1Empty,
            top = corrections.firstOrNull(), topFreq = corrections.firstOrNull()?.let { d.freq[it.lowercase()] } ?: 0,
            topMargin = touchReading?.topMargin ?: Double.POSITIVE_INFINITY,
            topKind = touchReading?.topKind ?: SlipKind.NEIGHBOUR_KEYS,
        )
    }
}
