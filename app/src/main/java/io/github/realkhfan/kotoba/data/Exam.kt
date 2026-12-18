package io.github.realkhfan.kotoba.data

import kotlin.math.roundToInt
import kotlin.random.Random

/** The parts of a JLPT exam, in the order the real test has them. */
enum class Part(val title: String, val japanese: String) {
    VOCABULARY("Vocabulary", "文字・語彙"),
    GRAMMAR("Grammar", "文法"),
    READING("Reading", "読解"),
    LISTENING("Listening", "聴解"),
}

/**
 * One exam question. [text] is Japanese; ⟦ and ⟧ mark the underlined part. [answer] indexes [options].
 * [hint] is the English meaning, shown where two options could otherwise both fit the Japanese alone.
 */
data class ExamQuestion(
    val part: Part,
    val prompt: String,
    val text: String,
    val options: List<String>,
    val answer: Int,
    val passage: String? = null,
    val clip: String? = null,
    val hint: String? = null,
    /** For listening: what was said, shown with the results. */
    val transcript: String? = null,
)

/** A scored section as on the real score report: which parts count towards it, its top score and its minimum to pass. */
data class Scored(val title: String, val parts: Set<Part>, val max: Int, val min: Int)

/**
 * A shorter exam with the real test's parts and pass marks (jlpt.jp): N5 and N4 score vocabulary, grammar and
 * reading together out of 120 and listening out of 60; N3 and N2 score three parts out of 60. Passing needs the
 * overall pass mark and every part's minimum.
 */
class ExamSpec(
    val level: Int,
    val minutes: Int,
    val pass: Int,
    val scored: List<Scored>,
    val kanji: Int, val spelling: Int, val context: Int, val form: Int, val star: Int,
    val reading: Int, val listening: Int,
) {
    val questions get() = kanji + spelling + context + form + star + reading + listening

    companion object {
        private val low = listOf(
            Scored("Vocabulary, grammar & reading", setOf(Part.VOCABULARY, Part.GRAMMAR, Part.READING), 120, 38),
            Scored("Listening", setOf(Part.LISTENING), 60, 19),
        )
        private val high = listOf(
            Scored("Vocabulary & grammar", setOf(Part.VOCABULARY, Part.GRAMMAR), 60, 19),
            Scored("Reading", setOf(Part.READING), 60, 19),
            Scored("Listening", setOf(Part.LISTENING), 60, 19),
        )

        fun of(level: Int): ExamSpec = when (level) {
            5 -> ExamSpec(5, 35, 80, low, 4, 3, 4, 6, 3, 4, 8)
            4 -> ExamSpec(4, 40, 90, low, 4, 4, 4, 6, 3, 5, 8)
            3 -> ExamSpec(3, 50, 95, high, 4, 4, 4, 7, 3, 6, 8)
            else -> ExamSpec(2, 55, 90, high, 4, 4, 4, 7, 3, 6, 8)
        }
    }
}

/** A reading text from exam-nX.txt with its questions; the first option of each is the right one. */
data class Passage(val id: String, val level: Int, val text: String, val questions: List<Pair<String, List<String>>>)

/** One line of a listening script: 'N' the narrator, 'F' a woman, 'M' a man. */
data class Line(val speaker: Char, val text: String)

/** A listening script: a talk with the question the narrator asks, or (ask null) one line to answer. The first option is right. */
data class Script(val id: String, val level: Int, val lines: List<Line>, val ask: String?, val options: List<String>) {
    /** What the clip says, for its name (see [Audio.script]): the question, the talk, then the question again. */
    val spoken get() = (listOfNotNull(ask) + lines.map { "${it.speaker}:${it.text}" } + listOfNotNull(ask)).joinToString("\n")
}

/** Builds an exam from the content, and scores it. Everything comes from [random], so a saved seed rebuilds the same exam. */
object Exam {
    fun make(library: Library, level: Int, random: Random): List<ExamQuestion> {
        val spec = ExamSpec.of(level)
        val words = pool(library.words, level, random)
        val contexts = contexts(library, level)
        // Reading and spelling questions only ask kanji of the level and easier ones, as the real test does.
        val levelKanji = library.kanji.filter { it.level >= level }.map { it.char.single() }.toSet()
        val inLevel = { w: Word -> w.hasKanji && w.written.all { !isKanjiChar(it) || it in levelKanji } }
        val usedWords = mutableSetOf<String>()
        fun nextWords(count: Int, filter: (Word) -> Boolean, make: (Word) -> ExamQuestion?): List<ExamQuestion> {
            val out = mutableListOf<ExamQuestion>()
            for (w in words) {
                if (out.size == count) break
                if (w.written in usedWords || !filter(w)) continue
                make(w)?.let { out += it; usedWords += w.written }
            }
            return out
        }
        val vocabulary =
            nextWords(spec.kanji, inLevel) { kanjiReading(it, library, contexts, random) } +
                nextWords(spec.spelling, inLevel) { spelling(it, library, contexts, level, random) } +
                nextWords(spec.context, { true }) { context(it, words, contexts, random) }
        val grammar = grammarForm(library, level, spec.form, random) + star(library, level, spec.star, random)
        return vocabulary + grammar + reading(library, level, spec.reading, random) + listening(library, level, spec.listening, random)
    }

    /** Mostly the level's own items, a quarter from the easier levels (the real test assumes those too). */
    private fun <T : Item> pool(items: List<T>, level: Int, random: Random): List<T> {
        val own = items.filter { it.level == level }.shuffled(random)
        val easier = items.filter { it.level > level }.shuffled(random)
        if (easier.isEmpty()) return own
        val out = mutableListOf<T>()
        var o = 0; var e = 0
        while (o < own.size || e < easier.size) {
            if (e < easier.size && (o >= own.size || out.size % 4 == 3)) out += easier[e++] else out += own[o++]
        }
        return out
    }

    /** Sentences a word can be shown in: the level's own and easier sentences and grammar examples. */
    private fun contexts(library: Library, level: Int): List<Example> =
        library.sentences.filter { it.level >= level }.map { Example(it.japanese, it.reading, it.english) } +
            library.grammar.filter { it.level >= level }.flatMap { it.examples }

    private fun isKanjiChar(c: Char) = c in '\u3400'..'\u9FFF' || c == '々'

    /** Where [word] stands in [sentence] on its own (not inside a longer kanji word), or -1. */
    internal fun find(sentence: String, word: String): Int {
        var i = sentence.indexOf(word)
        while (i >= 0) {
            val before = sentence.getOrNull(i - 1)
            val after = sentence.getOrNull(i + word.length)
            val clean = (before == null || !isKanjiChar(before) || !isKanjiChar(word.first())) &&
                (after == null || !isKanjiChar(after) || !isKanjiChar(word.last()))
            if (clean) return i
            i = sentence.indexOf(word, i + 1)
        }
        return -1
    }

    private fun contextFor(word: Word, contexts: List<Example>, random: Random): Example? =
        contexts.filter { find(it.japanese, word.written) >= 0 }.randomOrNull(random)

    private fun underline(sentence: String, at: Int, length: Int, replacement: String) =
        sentence.substring(0, at) + "⟦" + replacement + "⟧" + sentence.substring(at + length)

    private fun kanjiReading(w: Word, library: Library, contexts: List<Example>, random: Random): ExamQuestion? {
        val others = library.words.filter { it.written == w.written }.map { it.reading }.toSet()
        val wrong = Readings.near(w.reading, others, random)
        if (wrong.size < 3) return null
        val ctx = contextFor(w, contexts, random)
        val text = ctx?.let { underline(it.japanese, find(it.japanese, w.written), w.written.length, w.written) } ?: "⟦${w.written}⟧"
        return choice(Part.VOCABULARY, "How is the underlined word read?", text, w.reading, wrong, random)
    }

    private fun spelling(w: Word, library: Library, contexts: List<Example>, level: Int, random: Random): ExamQuestion? {
        val byChar = library.kanji.associateBy { it.char }
        // Another real spelling of the same reading would be right too, so those are never offered.
        val sameReading = library.words.filter { it.reading == w.reading }.map { it.written }.toSet()
        val candidates = mutableSetOf<String>()
        for ((i, c) in w.written.withIndex()) {
            val k = byChar[c.toString()] ?: continue
            val sounds = (k.on + k.kun.map { it.substringBefore('.') }).toSet()
            val similar = library.kanji.filter { it.char != k.char && (it.on + it.kun.map { r -> r.substringBefore('.') }).any(sounds::contains) }
            val fallback = library.kanji.filter { it.char != k.char && it.level >= level }
            for (other in similar.shuffled(random) + fallback.shuffled(random).take(6)) {
                candidates += w.written.substring(0, i) + other.char + w.written.substring(i + 1)
            }
        }
        val wrong = candidates.filter { it !in sameReading }.shuffled(random).take(3)
        if (wrong.size < 3) return null
        val ctx = contextFor(w, contexts, random)
        val text = ctx?.let { underline(it.japanese, find(it.japanese, w.written), w.written.length, w.reading) } ?: "⟦${w.reading}⟧"
        return choice(Part.VOCABULARY, "How is the underlined word written?", text, w.written, wrong, random)
    }

    /** Rough word class from the ending, so the other options are words of the same kind. */
    private fun kind(w: Word): Int = when {
        w.written.endsWith("する") -> 0
        w.reading.last() in "うくすつぬふむゆるぐずぶぷ" && w.written.last() == w.reading.last() -> 1
        w.written.endsWith("い") && w.reading.endsWith("い") && w.hasKanji -> 2
        else -> 3
    }

    private fun context(w: Word, words: List<Word>, contexts: List<Example>, random: Random): ExamQuestion? {
        if (w.written.length < 2 && !w.hasKanji) return null
        val ctx = contextFor(w, contexts, random) ?: return null
        val at = find(ctx.japanese, w.written)
        val wrong = words.filter {
            kind(it) == kind(w) && it.group != w.group && it.meaning != w.meaning && it.written !in ctx.japanese
        }.map { it.written }.distinct().shuffled(random).take(3)
        if (wrong.size < 3) return null
        val text = ctx.japanese.substring(0, at) + "（　　）" + ctx.japanese.substring(at + w.written.length)
        return choice(Part.VOCABULARY, "Which word fits in the brackets?", text, w.written, wrong, random, hint = ctx.english)
    }

    private fun grammarForm(library: Library, level: Int, count: Int, random: Random): List<ExamQuestion> =
        pool(library.grammar, level, random).mapNotNull { g -> g.questions.randomOrNull(random) }.take(count).map { gap ->
            val text = gap.sentence.replace("＿＿", "（　　）")
            choice(Part.GRAMMAR, "Which fits in the brackets?", text, gap.answer, gap.wrong, random, hint = gap.english)
        }

    private fun star(library: Library, level: Int, count: Int, random: Random): List<ExamQuestion> =
        pool(library.sentences.filter { it.chunks.size >= 4 }, level, random).mapNotNull { s ->
            val start = random.nextInt(s.chunks.size - 3)
            val window = s.chunks.subList(start, start + 4)
            if (window.toSet().size < 4) return@mapNotNull null
            val text = (s.chunks.take(start) + listOf("＿＿", "＿＿", "★", "＿＿") + s.chunks.drop(start + 4)).joinToString(" ")
            choice(Part.GRAMMAR, "Which piece goes in the ★ position?", text, window[2], window - window[2], random, hint = s.english)
        }.take(count)

    private fun reading(library: Library, level: Int, count: Int, random: Random): List<ExamQuestion> {
        val out = mutableListOf<ExamQuestion>()
        for (p in library.passages.filter { it.level == level }.shuffled(random)) {
            if (out.size >= count) break
            for ((q, options) in p.questions.take(count - out.size)) {
                out += choice(Part.READING, "Read the text and answer.", q, options[0], options.drop(1), random, passage = p.text)
            }
        }
        return out
    }

    private fun listening(library: Library, level: Int, count: Int, random: Random): List<ExamQuestion> {
        val scripts = library.scripts.filter { it.level == level }.shuffled(random)
        // Mostly talks with a question, a few quick replies, like the real test.
        val replies = scripts.filter { it.ask == null }.take(count / 3)
        val talks = scripts.filter { it.ask != null }.take(count - replies.size)
        return (talks + replies).map { s ->
            val prompt = if (s.ask == null) "Listen, then choose the best reply." else "Listen, then answer the question you hear."
            val said = s.lines.joinToString("\n") { "${speakers[it.speaker]}：${it.text}" }
            choice(Part.LISTENING, prompt, "", s.options[0], s.options.drop(1), random, clip = Audio.script(s))
                .copy(transcript = listOfNotNull(s.ask?.let { "Question: $it" }, said).joinToString("\n"))
        }
    }

    private val speakers = mapOf('N' to "Narrator", 'F' to "女", 'M' to "男")

    private fun choice(
        part: Part, prompt: String, text: String, right: String, wrong: List<String>, random: Random,
        hint: String? = null, passage: String? = null, clip: String? = null,
    ): ExamQuestion {
        val options = (wrong + right).shuffled(random)
        return ExamQuestion(part, prompt, text, options, options.indexOf(right), passage, clip, hint)
    }

    /** Each scored section gets its share of right answers, scaled to its top score; passing needs the total and every minimum. */
    fun score(spec: ExamSpec, questions: List<ExamQuestion>, answers: List<Int?>, time: Long): ExamResult {
        val parts = spec.scored.map { s ->
            val mine = questions.indices.filter { questions[it].part in s.parts }
            if (mine.isEmpty()) 0 else (s.max * mine.count { answers.getOrNull(it) == questions[it].answer }.toDouble() / mine.size).roundToInt()
        }
        val passed = parts.sum() >= spec.pass && parts.indices.all { parts[it] >= spec.scored[it].min }
        return ExamResult(time, passed, parts)
    }
}

/** Wrong readings that look like the right one: the near misses the real test offers (voicing, long vowels, small っ, ゃゅょ, ん). */
internal object Readings {
    private val voice = mapOf(
        'か' to "が", 'き' to "ぎ", 'く' to "ぐ", 'け' to "げ", 'こ' to "ご", 'さ' to "ざ", 'し' to "じ", 'す' to "ず", 'せ' to "ぜ", 'そ' to "ぞ",
        'た' to "だ", 'ち' to "ぢ", 'つ' to "づ", 'て' to "で", 'と' to "ど", 'は' to "ばぱ", 'ひ' to "びぴ", 'ふ' to "ぶぷ", 'へ' to "べぺ", 'ほ' to "ぼぽ",
    )
    private val unvoice: Map<Char, Char> = voice.flatMap { (plain, voiced) -> voiced.map { it to plain } }.toMap()
    private const val O_ROW = "おこそとのほもよろごぞどぼぽょ"
    private const val U_ROW = "うくすつぬふむゆるぐずづぶぷゅ"
    private const val E_ROW = "えけせてねへめれげぜでべぺ"
    private const val STOPS = "かきくけこさしすせそたちつてとぱぴぷぺぽ"
    private const val SMALL = "ゃゅょ"

    fun near(reading: String, avoid: Set<String>, random: Random): List<String> {
        val out = linkedSetOf<String>()
        val r = reading
        for (i in r.indices) {
            val c = r[i]
            voice[c]?.forEach { out += r.replaceRange(i, i + 1, it.toString()) }
            unvoice[c]?.let { out += r.replaceRange(i, i + 1, it.toString()) }
            val next = r.getOrNull(i + 1)
            // long vowels: drop one that is there, add one that isn't
            if ((c in O_ROW || c in U_ROW) && next == 'う' || c in E_ROW && next == 'い') out += r.removeRange(i + 1, i + 2)
            else if (c in O_ROW || c in U_ROW) out += r.substring(0, i + 1) + "う" + r.substring(i + 1)
            if (c == 'っ') out += r.removeRange(i, i + 1)
            else if (next != null && next in STOPS && i > 0 && c != 'ん') out += r.substring(0, i + 1) + "っ" + r.substring(i + 1)
            if (c in SMALL) SMALL.filter { it != c }.forEach { out += r.replaceRange(i, i + 1, it.toString()) }
            if (c == 'ん') out += r.removeRange(i, i + 1)
        }
        return out.filter { it != reading && it !in avoid && it.isNotEmpty() }.shuffled(random).take(3)
    }
}
