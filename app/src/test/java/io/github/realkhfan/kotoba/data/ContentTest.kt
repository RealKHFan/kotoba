package io.github.realkhfan.kotoba.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Loads the real asset files, so a broken line in them fails the build. */
val testLibrary: Library by lazy { Library.load { File("src/main/assets/$it").readText() } }

class ContentTest {
    private val lib = testLibrary

    @Test fun everySectionHasContent() {
        assertTrue(lib.words.size > 1000)
        assertTrue(lib.kanji.size > 240)
        assertTrue(lib.sentences.size > 150)
        assertTrue(lib.grammar.size > 100)
        assertEquals(46 + 25 + 33, lib.hiragana.size)
        assertEquals(lib.hiragana.size + 14, lib.katakana.size)
    }

    @Test fun everyLevelHasItsOwnContent() {
        // At least this much of each section per level, so a level can't lose a file without a test noticing.
        val least = mapOf(5 to listOf(500, 70, 25, 50), 4 to listOf(300, 100, 25, 50), 3 to listOf(800, 200, 40, 100), 2 to listOf(1500, 500, 40, 100))
        for (level in JLPT_LEVELS) {
            val (words, kanji, sentences, grammar) = least.getValue(level)
            assertTrue("N$level words", lib.words.count { it.level == level } >= words)
            assertTrue("N$level kanji", lib.kanji.count { it.level == level } >= kanji)
            assertTrue("N$level sentences", lib.sentences.count { it.level == level } >= sentences)
            assertTrue("N$level grammar", lib.grammar.count { it.level == level } >= grammar)
        }
        assertEquals(JLPT_LEVELS, lib.levels)
    }

    @Test fun kanjiMeaningsAreAllDifferent() {
        // Two kanji with the same meaning would make a meaning question with two right answers.
        val same = lib.kanji.groupBy { it.meaning }.filterValues { it.size > 1 }.mapValues { e -> e.value.map { it.char } }
        assertEquals(emptyMap<String, List<String>>(), same)
    }

    @Test fun newKanjiExamplesAreWordsFromTheList() {
        // N2 kanji examples are taken from the word list, so their readings are the checked ones.
        val words = lib.words.map { it.written to it.reading }.toSet()
        lib.kanji.filter { it.level == 2 }.forEach { k ->
            assertTrue(k.char, k.examples.isNotEmpty())
            k.examples.forEach { assertTrue("${k.char} ${it.japanese}", (it.japanese to it.reading) in words) }
        }
    }

    @Test fun kanjiOnAndKunReadingsAreKana() {
        val on = Regex("[ァ-ヺー]+")
        val kun = Regex("[ぁ-ゖー.]+")
        lib.kanji.forEach { k ->
            k.on.forEach { assertTrue("${k.char} on $it", on.matches(it)) }
            k.kun.forEach { assertTrue("${k.char} kun $it", kun.matches(it)) }
        }
    }

    @Test fun grammarAnswersHaveKanaReadingsAndIdsAreUnique() {
        assertEquals(lib.grammar.size, lib.grammar.map { it.id }.toSet().size)
        val kana = Regex("[ぁ-ゖァ-ヺー〜～・]+")
        lib.grammar.flatMap { it.questions }.forEach { q ->
            // Wrong options are shown as written; a reading only belongs to the right answer, after "=".
            q.wrong.forEach { assertFalse("${q.sentence}: $it", '=' in it) }
            if (q.answer.any(::isKanji)) assertTrue("${q.sentence} needs a reading", q.reading != null && kana.matches(q.reading!!))
        }
        lib.grammar.flatMap { it.examples }.forEach { e ->
            assertFalse("${e.japanese} reading still has kanji: ${e.reading}", e.reading.any(::isKanji))
        }
    }

    @Test fun wordsInASentenceAreTheSameAsTryingEveryWord() {
        // wordsIn only tries words whose first kanji is in the sentence; it must find exactly what trying all would.
        lib.sentences.forEach { s ->
            val slow = lib.words.filter { it.hasKanji && lib.finder(it)?.containsMatchIn(s.japanese) == true }
                .sortedByDescending { it.written.length }.distinctBy { it.written }
            assertEquals(s.japanese, slow, lib.wordsIn(s))
        }
    }

    @Test fun examTextsAreWellFormed() {
        lib.passages.forEach { p ->
            assertTrue(p.id, p.questions.size == 2)
            p.questions.forEach { (q, options) ->
                assertEquals("${p.id} $q", 4, options.toSet().size)
                assertTrue("${p.id} $q", options.all { it.isNotBlank() })
            }
        }
        lib.scripts.forEach { s ->
            assertTrue(s.id, s.lines.all { it.speaker in "NFM" && it.text.isNotBlank() })
            if (s.ask != null) {
                // A talk: a question about it, at least two speakers, four options.
                assertTrue(s.id, s.ask!!.endsWith("か。"))
                assertTrue(s.id, s.lines.map { it.speaker }.toSet().size >= 2)
                assertEquals(s.id, 4, s.options.toSet().size)
            } else {
                assertEquals(s.id, 1, s.lines.size)
                assertEquals(s.id, 3, s.options.toSet().size)
            }
        }
        // Ids are unique across levels, since they name the audio clips' content.
        assertEquals(lib.scripts.size, lib.scripts.map { it.id }.toSet().size)
        assertEquals(lib.passages.size, lib.passages.map { it.id }.toSet().size)
    }

    @Test fun alsoAnswersBelongToRealItemsAndDontRepeatTheMeaning() {
        val text = File("src/main/assets/also.txt").readText()
        val keys = text.lines().filter { '\t' in it && !it.startsWith("#") }.map { it.substringBefore('\t') }
        assertEquals(keys.size, keys.toSet().size)
        keys.forEach { assertTrue(it, lib.byKey[it] != null) }
    }

    @Test fun keysAreUnique() {
        val keys = lib.all.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun readingsAreKana() {
        val kana = Regex("[ぁ-ゖァ-ヺー]+")
        lib.words.forEach { assertTrue("${it.written} ${it.reading}", kana.matches(it.reading)) }
        lib.kanji.forEach { k -> k.examples.forEach { assertTrue("${k.char} ${it.reading}", kana.matches(it.reading)) } }
    }

    @Test fun grammarPointsAreComplete() {
        lib.grammar.forEach { g ->
            assertTrue(g.id, g.notes.isNotEmpty() && g.examples.size >= 2 && g.questions.size >= 2)
            g.questions.forEach { q ->
                assertEquals(g.id, 1, Regex("＿＿").findAll(q.sentence).count())
                assertEquals(g.id, 4, (q.wrong + q.answer).toSet().size)
            }
        }
    }

    @Test fun sentenceChunksMatchReadings() {
        lib.sentences.forEach { assertEquals(it.japanese, it.chunks.size, it.readings.size) }
    }

    @Test fun kanjiExamplesUseTheirKanji() {
        lib.kanji.forEach { k -> k.examples.forEach { assertTrue("${k.char} ${it.japanese}", k.char in it.japanese) } }
    }

    @Test fun lessonStaysInOneGroupAndSkipsLearned() {
        val first = lib.nextLesson(Section.WORDS) { false }
        assertEquals(10, first.size)
        assertTrue(first.all { it.group == first[0].group })
        val learned = first.map { it.key }.toSet()
        val second = lib.nextLesson(Section.WORDS) { it in learned }
        assertTrue(second.none { it.key in learned })
        assertEquals(1, lib.nextLesson(Section.GRAMMAR) { false }.size)
        assertEquals(listOf("あ", "い", "う", "え", "お"), lib.nextLesson(Section.HIRAGANA) { false }.map { (it as Kana).char })
        assertTrue(lib.nextLesson(Section.KANJI) { true }.isEmpty())
    }

    @Test fun parserReadsKanaOnlyWordsAndHeaders() {
        val words = Parser.words("# comment\n## 4 Test topic\nこれ|this\n食べる|たべる|to eat\n")
        assertEquals(listOf(Word("これ", "これ", "this", 4, "Test topic"), Word("食べる", "たべる", "to eat", 4, "Test topic")), words)
    }

    @Test fun findsWordsInRunningText() {
        fun word(w: String) = lib.words.first { it.written == w }
        assertTrue(lib.finder(word("食べる"))!!.containsMatchIn("朝ご飯を食べました。"))
        assertTrue(lib.finder(word("勉強する"))!!.containsMatchIn("日本語を勉強しています。"))
        assertTrue(lib.finder(word("高い"))!!.containsMatchIn("高かったです。"))
        assertFalse(lib.finder(word("行く"))!!.containsMatchIn("銀行で働いています。"))
        assertFalse(lib.finder(word("上"))!!.containsMatchIn("母は料理が上手です。"))
        assertFalse(lib.finder(word("花"))!!.containsMatchIn("花見に行きました。"))
        assertEquals(null, lib.finder(word("これ")))
    }

    @Test fun crossReferences() {
        val taberu = lib.words.first { it.written == "食べる" }
        assertEquals(listOf("食"), lib.kanjiIn(taberu).map { it.char })
        assertTrue(lib.examplesFor(taberu).isNotEmpty())
        val a = lib.katakana.first { it.char == "ア" }
        assertTrue(lib.wordsStartingWith(a).all { it.written.startsWith("ア") })
    }

    @Test fun everyWordAndKanjiHasMoreAnswers() {
        val also = Parser.also(File("src/main/assets/also.txt").readText())
        also.keys.forEach { assertTrue("Unknown key $it", it in lib.byKey) }
        assertTrue(also.values.none { "," in it })
        // Most words have other ways to say them; the list must not quietly lose a section.
        assertTrue(lib.words.count { it.key in also } > lib.words.size / 2)
        assertTrue(lib.kanji.count { it.key in also } > lib.kanji.size / 2)
        assertEquals(listOf("please (go ahead); here you are", "here you go; go ahead; after you; here"), lib.meanings(lib.words.first { it.written == "どうぞ" }))
    }
    @Test fun examTextsStayWithinTheirLevel() {
        val kanjiUpTo = { level: Int -> lib.kanji.filter { it.level >= level }.map { it.char.single() }.toSet() }
        fun isKanji(c: Char) = c in '\u3400'..'\u9FFF'
        for (level in JLPT_LEVELS) {
            val allowed = kanjiUpTo(level)
            val passages = lib.passages.filter { it.level == level }
            val scripts = lib.scripts.filter { it.level == level }
            assertTrue("N$level reading texts", passages.size >= 6)
            assertTrue("N$level talks", scripts.count { it.ask != null } >= 10)
            assertTrue("N$level replies", scripts.count { it.ask == null } >= 4)
            // What is shown on screen uses only kanji of the level and easier ones, as the real test does.
            val shown = passages.flatMap { p -> listOf(p.text) + p.questions.flatMap { (q, o) -> listOf(q) + o } } + scripts.flatMap { it.options }
            shown.forEach { text ->
                val above = text.filter { isKanji(it) && it !in allowed }
                assertTrue("N$level: $above in $text", above.isEmpty())
            }
            (passages.flatMap { it.questions.map { q -> q.second } } + scripts.map { it.options }).forEach { o ->
                assertEquals("repeated option in $o", o.size, o.toSet().size)
            }
        }
        assertEquals(lib.scripts.size, lib.scripts.map { it.id }.toSet().size)
    }
}
