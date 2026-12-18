package io.github.realkhfan.kotoba.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ExamTest {
    private val lib = testLibrary

    @Test fun everyLevelMakesAFullExamWithTheRealParts() {
        for (level in JLPT_LEVELS) repeat(25) { seed ->
            val spec = ExamSpec.of(level)
            val qs = Exam.make(lib, level, Random(seed))
            val name = "N$level seed $seed"
            assertEquals(name, spec.questions, qs.size)
            assertEquals(name, spec.kanji + spec.spelling + spec.context, qs.count { it.part == Part.VOCABULARY })
            assertEquals(name, spec.form + spec.star, qs.count { it.part == Part.GRAMMAR })
            assertEquals(name, spec.reading, qs.count { it.part == Part.READING })
            assertEquals(name, spec.listening, qs.count { it.part == Part.LISTENING })
            // In the real test's order: vocabulary, grammar, reading, listening.
            assertEquals(name, qs.map { it.part }.sorted(), qs.map { it.part })
            qs.forEach { q ->
                assertTrue("$name ${q.text}", q.options.size in 3..4)
                assertEquals("$name repeated option in ${q.options}", q.options.size, q.options.toSet().size)
                assertTrue(q.answer in q.options.indices)
                if (q.part == Part.LISTENING) assertTrue(q.clip != null && q.transcript != null)
                if (q.part == Part.READING) assertTrue(q.passage != null)
            }
        }
    }

    @Test fun theSameSeedMakesTheSameExam() {
        assertEquals(Exam.make(lib, 5, Random(7)), Exam.make(lib, 5, Random(7)))
        assertTrue(Exam.make(lib, 5, Random(7)) != Exam.make(lib, 5, Random(8)))
    }

    @Test fun readingAndSpellingQuestionsUnderlineTheWord() = JLPT_LEVELS.forEach { level ->
        val spec = ExamSpec.of(level)
        val qs = Exam.make(lib, level, Random(3))
        val reading = qs.filter { it.prompt == "How is the underlined word read?" }
        val spelling = qs.filter { it.prompt == "How is the underlined word written?" }
        assertEquals(spec.kanji, reading.size)
        assertEquals(spec.spelling, spelling.size)
        (reading + spelling).forEach { q ->
            val marked = q.text.substringAfter('⟦').substringBefore('⟧')
            assertTrue(q.text, marked.isNotEmpty())
            // A reading question underlines the word in kanji and offers kana; a spelling question the other way round.
            val written = if (q in reading) marked else q.options[q.answer]
            val levelKanji = lib.kanji.filter { it.level >= level }.map { it.char.single() }.toSet()
            assertTrue("$written has kanji above N$level", written.all { it !in '\u3400'..'\u9FFF' || it in levelKanji })
            if (q in reading) assertTrue(lib.words.any { it.written == marked && it.reading == q.options[q.answer] })
            else assertTrue(lib.words.any { it.reading == marked && it.written == q.options[q.answer] })
        }
    }

    @Test fun nearReadingsAreReallyNear() {
        val wrong = Readings.near("がっこう", emptySet(), Random(1))
        assertEquals(3, wrong.size)
        wrong.forEach { assertTrue(it, it != "がっこう" && kotlin.math.abs(it.length - 4) <= 1) }
        // Every way to change one sound comes up across seeds: voicing, long vowels, small っ.
        val all = (0..40).flatMap { Readings.near("がっこう", emptySet(), Random(it)) }.toSet()
        assertTrue(all.containsAll(listOf("かっこう", "がこう", "がっこ")))
        assertFalse(Readings.near("きょう", setOf("きよう"), Random(2)).contains("きよう"))
    }

    @Test fun wordsAreFoundOnlyOnTheirOwn() {
        assertEquals(3, Exam.find("銀行へ行きます", "行"))
        assertEquals(-1, Exam.find("銀行です", "行"))
        assertEquals(0, Exam.find("学校へ行きます", "学校"))
    }

    @Test fun scoringNeedsTheTotalAndEveryPart() {
        val n5 = ExamSpec.of(5)
        val qs = Exam.make(lib, 5, Random(1))
        val right = qs.map { it.answer }
        Exam.score(n5, qs, right, 0).let { assertEquals(listOf(120, 60), it.parts); assertTrue(it.passed) }
        Exam.score(n5, qs, qs.map { null }, 0).let { assertEquals(0, it.total); assertFalse(it.passed) }
        // 120 is far above the overall pass mark (80), but listening below its minimum fails the exam, as in the real test.
        val noListening = qs.mapIndexed { i, q -> if (q.part == Part.LISTENING) null else right[i] }
        Exam.score(n5, qs, noListening, 0).let { assertEquals(listOf(120, 0), it.parts); assertFalse(it.passed) }

        val n3 = ExamSpec.of(3)
        val qs3 = Exam.make(lib, 3, Random(1))
        val noReading = qs3.mapIndexed { i, q -> if (q.part == Part.READING) null else q.answer.also { assertTrue(i >= 0) } }
        Exam.score(n3, qs3, noReading, 0).let { assertEquals(listOf(60, 0, 60), it.parts); assertFalse(it.passed) }
        Exam.score(n3, qs3, qs3.map { it.answer }, 0).let { assertEquals(180, it.total); assertTrue(it.passed) }
    }

    @Test fun theN2ExamIsScoredInThreePartsLikeN3() {
        val n2 = ExamSpec.of(2)
        assertEquals(listOf(60, 60, 60), n2.scored.map { it.max })
        val qs = Exam.make(lib, 2, Random(5))
        Exam.score(n2, qs, qs.map { it.answer }, 0).let { assertEquals(listOf(60, 60, 60), it.parts); assertTrue(it.passed) }
        // Each part needs its minimum: all of reading wrong fails even with everything else right (120 > 90).
        val noReading = qs.map { q -> if (q.part == Part.READING) null else q.answer }
        Exam.score(n2, qs, noReading, 0).let { assertEquals(120, it.total); assertFalse(it.passed) }
        // For any answers: passed exactly when the total reaches the pass mark and every part its minimum.
        repeat(40) { seed ->
            val r = Random(seed)
            val answers = qs.map { q -> if (r.nextInt(100) < 30 + seed) q.answer else null }
            val result = Exam.score(n2, qs, answers, 0)
            val enough = result.total >= n2.pass && result.parts.zip(n2.scored).all { (got, part) -> got >= part.min }
            assertEquals("seed $seed ${result.parts}", enough, result.passed)
        }
    }

    @Test fun examQuestionsComeFromTheirLevelMostly() {
        // Three of every four words in the vocabulary part are the exam's own level, the rest easier; never harder.
        JLPT_LEVELS.forEach { level ->
            val levels = (0 until 10).flatMap { seed ->
                Exam.make(lib, level, Random(seed)).filter { it.prompt == "How is the underlined word read?" }.mapNotNull { q ->
                    val marked = q.text.substringAfter('⟦').substringBefore('⟧')
                    lib.words.firstOrNull { it.written == marked && it.reading == q.options[q.answer] }?.level
                }
            }
            assertTrue("N$level", levels.isNotEmpty() && levels.all { it >= level })
            assertTrue("N$level own level ${levels.count { it == level }} of ${levels.size}", levels.count { it == level } * 2 > levels.size)
        }
    }

    @Test fun listeningClipsAndReadingTextsBelongToTheLevel() = JLPT_LEVELS.forEach { level ->
        val qs = Exam.make(lib, level, Random(11))
        val texts = lib.passages.filter { it.level == level }.map { it.text }.toSet()
        qs.filter { it.part == Part.READING }.forEach { q -> assertTrue("N$level", q.passage in texts) }
        val clips = lib.scripts.filter { it.level == level }.map { Audio.script(it) }.toSet()
        qs.filter { it.part == Part.LISTENING }.forEach { q -> assertTrue("N$level ${q.clip}", q.clip in clips) }
    }

    @Test fun passMarksAreTheRealOnes() {
        assertEquals(listOf(80, 90, 95, 90), listOf(5, 4, 3, 2).map { ExamSpec.of(it).pass })
        assertEquals(listOf(120, 60), ExamSpec.of(5).scored.map { it.max })
        assertEquals(listOf(38, 19), ExamSpec.of(4).scored.map { it.min })
        assertEquals(listOf(19, 19, 19), ExamSpec.of(3).scored.map { it.min })
        listOf(5, 4, 3, 2).forEach { assertEquals(180, ExamSpec.of(it).scored.sumOf { s -> s.max }) }
    }
}
