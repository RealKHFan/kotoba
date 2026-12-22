package io.github.realkhfan.kotoba.data

enum class Section(val title: String, val japanese: String, val prefix: String, val lessonSize: Int) {
    HIRAGANA("Hiragana", "ひらがな", "h", 5),
    KATAKANA("Katakana", "カタカナ", "k", 5),
    WORDS("Words", "単語", "w", 10),
    SENTENCES("Sentences", "文", "s", 5),
    GRAMMAR("Grammar", "文法", "g", 1),
    KANJI("Kanji", "漢字", "j", 5),
}

/** The JLPT levels Kotoba teaches, easiest first. A level's grammar and exam come from grammar-nX.txt and exam-nX.txt. */
val JLPT_LEVELS = listOf(5, 4, 3, 2)

/**
 * Something that can be learned and reviewed. The key is stable across app updates. Keys and search texts are
 * worked out once per item, because lists of thousands of items look them up on every screen update.
 */
sealed interface Item {
    val key: String
    val section: Section
    /** Lesson group: a kana row, a word topic, ... */
    val group: String
    /** JLPT level: 5 (easiest) to 2. */
    val level: Int
    val searchText: String
}

data class Kana(val char: String, val romaji: String, override val section: Section, override val group: String) : Item {
    override val key = "${section.prefix}:$char"
    override val level get() = 5
    override val searchText get() = "$char $romaji"
}

data class Word(
    val written: String,
    val reading: String,
    val meaning: String,
    override val level: Int,
    override val group: String,
) : Item {
    override val key = "w:$written|$reading"
    override val section get() = Section.WORDS
    // The romaji with and without the apostrophe of n' (kin'youbi), so either finds the word.
    override val searchText by lazy { toRomaji(reading).let { r -> "$written $reading $r ${r.replace("'", "")} $meaning" } }
    val hasKanji = written.any(::isKanji)
}

data class Example(val japanese: String, val reading: String, val english: String)

data class Kanji(
    val char: String,
    val meaning: String,
    val on: List<String>,
    val kun: List<String>,
    val examples: List<Example>,
    override val level: Int,
    override val group: String,
) : Item {
    override val key = "j:$char"
    override val section get() = Section.KANJI
    override val searchText by lazy {
        "$char $meaning ${on.joinToString(" ")} ${kun.joinToString(" ")} ${(on + kun).joinToString(" ") { toRomaji(it.replace(".", "")) }}"
    }
}

data class Sentence(
    val chunks: List<String>,
    val readings: List<String>,
    val english: String,
    override val level: Int,
    override val group: String,
) : Item {
    val japanese = chunks.joinToString("")
    val reading = readings.joinToString("")
    override val key = "s:$japanese"
    override val section get() = Section.SENTENCES
    override val searchText get() = "$japanese $reading $english"
}

/** A fill-in-the-gap question. The sentence contains ＿＿ where the answer goes; [reading] is set when the answer has kanji. */
data class Gap(val sentence: String, val english: String, val answer: String, val wrong: List<String>, val reading: String? = null)

data class Grammar(
    val id: String,
    val title: String,
    val meaning: String,
    val form: String,
    val notes: List<String>,
    val examples: List<Example>,
    val questions: List<Gap>,
    override val level: Int,
) : Item {
    override val key = "g:$id"
    override val section get() = Section.GRAMMAR
    override val group = "N$level"
    override val searchText get() = "$title $meaning $form"
}

/** Parsers for the text files in assets. The files are ours, so a bad line is a bug and throws. */
object Parser {
    private class Header(val level: Int, val topic: String)

    private fun header(line: String): Header {
        val parts = line.removePrefix("## ").trim().split(' ', limit = 2)
        return Header(parts[0].toInt(), parts.getOrElse(1) { "N${parts[0]}" })
    }

    private fun isComment(line: String) = line.isEmpty() || (line.startsWith("#") && !line.startsWith("## "))

    /** Runs [row] for every content line with the current group header. */
    private fun <T> rows(text: String, row: (line: String, h: Header) -> T): List<T> {
        var h = Header(0, "")
        return text.lineSequence().map(String::trim).mapNotNull { line ->
            when {
                isComment(line) -> null
                line.startsWith("## ") -> { h = header(line); null }
                else -> row(line, h)
            }
        }.toList()
    }

    fun words(text: String): List<Word> = rows(text) { line, h ->
        val f = line.split('|')
        when (f.size) {
            2 -> Word(f[0], f[0], f[1], h.level, h.topic)
            3 -> Word(f[0], f[1], f[2], h.level, h.topic)
            else -> error("Bad word line: $line")
        }
    }

    fun kanji(text: String): List<Kanji> = rows(text) { line, h ->
        val f = line.split('|')
        require(f.size == 5) { "Bad kanji line: $line" }
        val examples = f[4].split("; ").map {
            val e = it.split(' ', limit = 3)
            require(e.size == 3) { "Bad kanji example: $it" }
            Example(e[0], e[1], e[2])
        }
        Kanji(f[0], f[1], readings(f[2]), readings(f[3]), examples, h.level, h.topic)
    }

    private fun readings(s: String) = s.split('、').filter(String::isNotEmpty)

    fun sentences(text: String): List<Sentence> = rows(text) { line, h ->
        val f = line.split('|')
        require(f.size == 3) { "Bad sentence line: $line" }
        val chunks = f[0].split(' ')
        val readings = f[1].split(' ')
        require(chunks.size == readings.size) { "Chunks and readings differ: $line" }
        Sentence(chunks, readings, f[2], h.level, h.topic)
    }

    fun grammar(text: String): List<Grammar> {
        val out = mutableListOf<Grammar>()
        var level = 0
        var id: String? = null
        val fields = mutableMapOf<String, String>()
        val notes = mutableListOf<String>()
        val examples = mutableListOf<Example>()
        val questions = mutableListOf<Gap>()
        fun flush() {
            val current = id ?: return
            out += Grammar(
                current, fields.getValue("title"), fields.getValue("meaning"), fields.getValue("form"),
                notes.toList(), examples.toList(), questions.toList(), level,
            )
            fields.clear(); notes.clear(); examples.clear(); questions.clear()
        }
        for (line in text.lineSequence().map(String::trim)) {
            when {
                line.startsWith("## ") -> level = header(line).level
                isComment(line) -> Unit
                line.startsWith("= ") -> { flush(); id = line.removePrefix("= ") }
                else -> {
                    val key = line.substringBefore(": ")
                    val value = line.substringAfter(": ")
                    val f = value.split('|')
                    when (key) {
                        "note" -> notes += value
                        "ex" -> { require(f.size == 3) { "Bad example: $line" }; examples += Example(f[0], f[1], f[2]) }
                        "q" -> {
                            require(f.size == 6) { "Bad question: $line" }
                            val answer = f[2].substringBefore('=')
                            questions += Gap(f[0], f[1], answer, f.drop(3), f[2].substringAfter('=', "").ifEmpty { null })
                        }
                        else -> fields[key] = value
                    }
                }
            }
        }
        flush()
        return out
    }

    /**
     * Reading texts and listening scripts for one level's exam. "= read <id>" starts a text ("text:" lines, then
     * "q: question|right|wrong|..."), "= talk <id>" a talk ("ask:" the question, "say: F|..." lines, "opt: right|wrong|..."),
     * "= reply <id>" one line to answer ("say:" and "opt:").
     */
    fun exam(text: String, level: Int): Pair<List<Passage>, List<Script>> {
        val passages = mutableListOf<Passage>()
        val scripts = mutableListOf<Script>()
        var kind: String? = null
        var id = ""
        val body = mutableListOf<String>()
        val questions = mutableListOf<Pair<String, List<String>>>()
        val lines = mutableListOf<Line>()
        var ask: String? = null
        var options = emptyList<String>()
        fun flush() {
            when (kind) {
                null -> return
                "read" -> {
                    require(body.isNotEmpty() && questions.isNotEmpty()) { "Reading $id needs text and questions" }
                    passages += Passage(id, level, body.joinToString("\n"), questions.toList())
                }
                else -> {
                    require(lines.isNotEmpty() && options.size >= 3) { "Script $id needs lines and options" }
                    require((kind == "talk") == (ask != null)) { "Script $id: a talk asks a question, a reply doesn't" }
                    scripts += Script(id, level, lines.toList(), ask, options)
                }
            }
            kind = null; body.clear(); questions.clear(); lines.clear(); ask = null; options = emptyList()
        }
        for (line in text.lineSequence().map(String::trim)) {
            when {
                isComment(line) || line.startsWith("## ") -> Unit
                line.startsWith("= ") -> {
                    flush()
                    val f = line.removePrefix("= ").split(' ')
                    require(f.size == 2 && f[0] in setOf("read", "talk", "reply")) { "Bad exam block: $line" }
                    kind = f[0]; id = f[1]
                }
                line.startsWith("text: ") -> body += line.removePrefix("text: ")
                line.startsWith("q: ") -> {
                    val f = line.removePrefix("q: ").split('|')
                    require(f.size in 4..5) { "Bad reading question: $line" }
                    questions += f[0] to f.drop(1)
                }
                line.startsWith("ask: ") -> ask = line.removePrefix("ask: ")
                line.startsWith("say: ") -> {
                    val f = line.removePrefix("say: ").split('|')
                    require(f.size == 2 && f[0].length == 1 && f[0][0] in "NFM") { "Bad script line: $line" }
                    lines += Line(f[0][0], f[1])
                }
                line.startsWith("opt: ") -> options = line.removePrefix("opt: ").split('|')
                else -> error("Bad exam line: $line")
            }
        }
        flush()
        return passages to scripts
    }

    /** More English answers for typed meanings, by item key: "w:どうぞ|どうぞ\there you go; go ahead". */
    fun also(text: String): Map<String, String> = text.lineSequence().map(String::trim)
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .associate { line ->
            val f = line.split('\t')
            require(f.size == 2) { "Bad answers line: $line" }
            f[0] to f[1]
        }
}

class Library(
    val words: List<Word>,
    val kanji: List<Kanji>,
    val sentences: List<Sentence>,
    val grammar: List<Grammar>,
    /**
     * strokes.txt by character. The 2.7 MB file is only read when strokes are first needed (or by [warmUp] in the
     * background after start), and each character's points only when it is first drawn (see [strokesOf]).
     */
    strokes: () -> Map<String, String> = { emptyMap() },
    private val also: Map<String, String> = emptyMap(),
    val passages: List<Passage> = emptyList(),
    val scripts: List<Script> = emptyList(),
) {
    /** JLPT levels that have content, easiest first: 5, 4, 3, 2. */
    val levels: List<Int> by lazy { all.map { it.level }.distinct().sortedDescending() }

    val hiragana = KanaChart.items(Section.HIRAGANA)
    val katakana = KanaChart.items(Section.KATAKANA)

    fun items(section: Section): List<Item> = when (section) {
        Section.HIRAGANA -> hiragana
        Section.KATAKANA -> katakana
        Section.WORDS -> words
        Section.SENTENCES -> sentences
        Section.GRAMMAR -> grammar
        Section.KANJI -> kanji
    }

    val all: List<Item> by lazy { Section.entries.flatMap(::items) }
    val byKey: Map<String, Item> by lazy { all.associateBy { it.key } }
    private val kanjiByChar by lazy { kanji.associateBy { it.char } }

    /** The next unlearned items of open levels, kept within one group so a lesson stays on one topic. */
    fun nextLesson(section: Section, size: Int = section.lessonSize, open: (Item) -> Boolean = { true }, learned: (String) -> Boolean): List<Item> {
        val items = items(section).filter(open)
        val first = items.indexOfFirst { !learned(it.key) }
        if (first < 0) return emptyList()
        val group = items[first].group
        return items.drop(first).takeWhile { it.group == group }.filter { !learned(it.key) }.take(size)
    }

    private val strokeLines by lazy(strokes)
    private val parsedStrokes = HashMap<String, List<Stroke>>()

    /** Reads what the first screens don't need (stroke data, word lookups), so opening a kanji later doesn't wait for it. */
    fun warmUp() {
        strokeLines.size
        byFirstKanji.size
        readingsByWritten.size
    }

    /** Stroke order for one kana or kanji, or null if there is none. */
    fun strokesOf(char: String): List<Stroke>? {
        val line = strokeLines[char] ?: return null
        return synchronized(parsedStrokes) { parsedStrokes.getOrPut(char) { Strokes.parseOne(line) } }
    }

    /** Everything that counts as right when typing what [item] means: its meaning, then other ways to say it. */
    fun meanings(item: Item): List<String> = when (item) {
        is Word -> listOfNotNull(item.meaning, also[item.key])
        is Kanji -> listOfNotNull(item.meaning, also[item.key])
        else -> emptyList()
    }

    // Every reading a written word has in the word list and the kanji examples: 一日 is いちにち and ついたち.
    private val readingsByWritten by lazy {
        val out = HashMap<String, MutableSet<String>>()
        words.forEach { out.getOrPut(it.written) { mutableSetOf() } += it.reading }
        kanji.forEach { k -> k.examples.forEach { out.getOrPut(it.japanese) { mutableSetOf() } += it.reading } }
        out
    }

    private val kanjiBySound by lazy {
        val out = HashMap<String, MutableList<Kanji>>()
        kanji.forEach { k -> soundsOf(k).forEach { out.getOrPut(it) { mutableListOf() } += k } }
        out
    }
    private val spellingsByReading by lazy { words.groupBy({ it.reading }, { it.written }).mapValues { it.value.toSet() } }

    fun kanjiOf(char: String): Kanji? = kanjiByChar[char]

    /** A kanji's on readings and the kun readings without their okurigana: 生 is セイ, ショウ, い, う, なま... */
    fun soundsOf(k: Kanji): Set<String> = (k.on + k.kun.map { it.substringBefore('.') }).toSet()

    /** Kanji that have [sound] among [soundsOf]. */
    fun kanjiSounding(sound: String): List<Kanji> = kanjiBySound[sound].orEmpty()

    /** Every way the word list writes [reading]: かえる is 帰る, 変える, 返る... */
    fun spellingsOf(reading: String): Set<String> = spellingsByReading[reading].orEmpty()

    /** The readings [written] has as a word or kanji example; empty if it is neither. */
    fun readingsOf(written: String): Set<String> = readingsByWritten[written].orEmpty()

    fun kanjiIn(word: Word): List<Kanji> = word.written.mapNotNull { kanjiByChar[it.toString()] }.distinct()

    fun wordsWith(kanji: Kanji): List<Word> = words.filter { kanji.char in it.written }

    /**
     * Finds a word in running text. Verbs and adjectives are matched by their stem, so 食べる finds 食べました;
     * the stem must not touch another kanji, so 行く doesn't match 銀行 and 上 doesn't match 上手.
     * Kana words are only matched when they are at least three characters long.
     */
    internal fun finder(word: Word): Regex? {
        val w = word.written
        val kanjiClass = "[\\u3400-\\u9FFF々]"
        return when {
            !word.hasKanji -> if (w.length >= 3) Regex(Regex.escape(w)) else null
            w.endsWith("する") -> Regex("(?<!$kanjiClass)" + Regex.escape(w.dropLast(2)) + "(?!$kanjiClass)")
            w.last() in 'ぁ'..'ゖ' -> Regex("(?<!$kanjiClass)" + Regex.escape(w.dropLast(1)) + "[ぁ-ゖ]")
            else -> Regex("(?<!$kanjiClass)" + Regex.escape(w) + "(?!$kanjiClass)")
        }
    }

    private val finders = HashMap<Word, Regex?>()
    private fun finderFor(word: Word) = synchronized(finders) { finders.getOrPut(word) { finder(word) } }

    fun examplesFor(word: Word): List<Example> {
        val find = finderFor(word) ?: return emptyList()
        val fromSentences = sentences.filter { find.containsMatchIn(it.japanese) }.map { Example(it.japanese, it.reading, it.english) }
        val fromGrammar = grammar.flatMap { it.examples }.filter { find.containsMatchIn(it.japanese) }
        return (fromSentences + fromGrammar).distinctBy { it.japanese }
    }

    // Positions of the words with kanji, by their first kanji, so a sentence only tries the words whose kanji it has.
    private val byFirstKanji by lazy {
        words.indices.filter { words[it].hasKanji }.groupBy { words[it].written.first(::isKanji) }
    }

    /** Words in a sentence that are written with kanji, longest first (in list order when equally long). */
    fun wordsIn(sentence: Sentence): List<Word> = sentence.japanese.toSet()
        .flatMap { byFirstKanji[it].orEmpty() }.sorted().map { words[it] }
        .filter { finderFor(it)?.containsMatchIn(sentence.japanese) == true }
        .sortedByDescending { it.written.length }.distinctBy { it.written }

    /** Katakana words keep their reading in katakana, so this finds the right script on its own. */
    fun wordsStartingWith(kana: Kana): List<Word> = words.filter { it.reading.startsWith(kana.char) }

    companion object {
        fun load(open: (String) -> String): Library {
            val exams = JLPT_LEVELS.map { Parser.exam(open("exam-n$it.txt"), it) }
            return Library(
                Parser.words(open("words.txt")),
                Parser.kanji(open("kanji.txt")),
                Parser.sentences(open("sentences.txt")),
                JLPT_LEVELS.flatMap { Parser.grammar(open("grammar-n$it.txt")) },
                { Strokes.index(open("strokes.txt")) },
                Parser.also(open("also.txt")),
                exams.flatMap { it.first },
                exams.flatMap { it.second },
            )
        }
    }
}
