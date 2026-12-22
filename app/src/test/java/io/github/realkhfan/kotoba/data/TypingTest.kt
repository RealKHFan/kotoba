package io.github.realkhfan.kotoba.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TypingTest {
    @Test fun romajiToKana() {
        assertEquals("たべる", Romaji.toKana("taberu"))
        assertEquals("こんにちわ", Romaji.toKana("konnichiwa"))
        assertEquals("がっこう", Romaji.toKana("gakkou"))
        assertEquals("まっちゃ", Romaji.toKana("matcha"))
        assertEquals("しゃしん", Romaji.toKana("shashin", final = true))
        assertEquals("しゃしん", Romaji.toKana("syasin", final = true))
        assertEquals("きょう", Romaji.toKana("kyou"))
        assertEquals("こーひー", Romaji.toKana("ko-hi-"))
        assertEquals("ぱーてぃー", Romaji.toKana("pa-thi-"))
        assertEquals("ほん", Romaji.toKana("honn"))
        assertEquals("ほn", Romaji.toKana("hon"))
        assertEquals("ほん", Romaji.toKana("hon", final = true))
        assertEquals("きんえん", Romaji.toKana("kin'en", final = true))
        assertEquals("かんじ", Romaji.toKana("kanji"))
        assertEquals("おんな", Romaji.toKana("onna"))
        assertEquals("きy", Romaji.toKana("kiy"))
        assertEquals("日本ご", Romaji.toKana("日本go"))
        assertEquals("を", Romaji.toKana("wo"))
        assertEquals("ぁ", Romaji.toKana("xa"))
        // Hepburn writes ん as m before b, m and p.
        assertEquals("しんぶん", Romaji.toKana("shimbun", final = true))
        assertEquals("さんぽ", Romaji.toKana("sampo"))
        assertEquals("せんもん", Romaji.toKana("semmon", final = true))
        assertEquals("てんぷら", Romaji.toKana("tempura"))
        assertEquals("あんま", Romaji.toKana("amma"))
        assertEquals("かめら", Romaji.toKana("kamera"))
    }

    private fun typed(reading: String) = Typed(testLibrary.words.first(), "", "", true, kana = true, accepted = listOf(reading))

    @Test fun dzAndZSoundTheSameWhenTyped() {
        assertTrue(typed("つづく").isRight("tsuzuku"))
        assertTrue(typed("つづく").isRight("tsuduku"))
        assertTrue(typed("はなぢ").isRight("hanaji"))
        assertTrue(typed("ちぢむ").isRight("chijimu"))
        assertFalse(typed("つづく").isRight("tsuzuki"))
    }

    @Test fun nBeforeAVowelCanBeTypedWithOrWithoutTheApostrophe() {
        assertTrue(typed("げんいん").isRight("gen'in"))
        assertTrue(typed("げんいん").isRight("genin"))
        assertTrue(typed("ほんや").isRight("honya"))
        assertTrue(typed("れんあい").isRight("renai"))
        assertFalse(typed("げんいん").isRight("genn"))
        assertFalse(typed("ほんや").isRight("hoya"))
    }

    @Test fun everyWordCanBeTypedAsTheRomajiTheAppShows() {
        // What Settings → romaji shows under a word must be accepted when typed back, apostrophe or not.
        val failing = testLibrary.words.filter { w ->
            val t = typed(w.reading)
            val r = toRomaji(w.reading)
            !t.isRight(r) || !t.isRight(r.replace("'", ""))
        }.map { "${it.reading} ${toRomaji(it.reading)}" }
        assertEquals(emptyList<String>(), failing.take(20))
    }

    @Test fun everyKanaCanBeTypedAsItsRomaji() {
        val failing = (testLibrary.hiragana + testLibrary.katakana).filter { k ->
            !typed(k.char).isRight(k.romaji)
        }.map { "${it.char} ${it.romaji}" }
        assertEquals(emptyList<String>(), failing)
    }

    @Test fun typedAnswers() {
        val word = testLibrary.words.first { it.written == "食べる" }
        val q = Typed(word, "", "to eat", false, kana = true, accepted = listOf(word.reading, word.written))
        assertTrue(q.isRight("taberu"))
        assertTrue(q.isRight("たべる"))
        assertTrue(q.isRight("食べる"))
        assertTrue(q.isRight(" TABERU "))
        assertFalse(q.isRight("tabero"))
        assertFalse(q.isRight(""))
        val coffee = Typed(word, "", "coffee", false, kana = true, accepted = listOf("コーヒー"))
        assertTrue(coffee.isRight("ko-hi-"))
        assertTrue(coffee.isRight("koohii"))
        assertFalse(coffee.isRight("kohi"))
        assertEquals("きゃあ", Romaji.spellLong("きゃー"))
        val shi = testLibrary.hiragana.first { it.char == "し" }
        val kanaQ = Typed(shi, "", "し", true, kana = false, accepted = listOf(shi.romaji, shi.char))
        assertTrue(kanaQ.isRight("shi"))
        assertTrue(kanaQ.isRight("si"))
        assertFalse(kanaQ.isRight("su"))
    }

    @Test fun answerModeDecidesQuestionKind() {
        val words = testLibrary.words.filter { it.hasKanji }.take(60)
        val choose = Quiz(testLibrary, Random(3), Settings(answers = AnswerMode.CHOICE))
        assertTrue(words.none { choose.question(it) is Typed })
        val type = Quiz(testLibrary, Random(3), Settings(answers = AnswerMode.TYPE))
        val kinds = words.map { type.question(it) }
        // Type means type: no multiple choice at all, meanings are typed in English.
        assertTrue(kinds.all { it is Typed })
        assertTrue(kinds.any { it is Typed && it.english })
        // Every grammar answer can be typed in kana: kana answers as they are, kanji ones through their reading.
        testLibrary.grammar.forEach { g ->
            val q = type.question(g) as Typed
            assertTrue(g.id, q.accepted.any { a -> a.all { it in 'ぁ'..'ゖ' || it in 'ァ'..'ヺ' || it == 'ー' || it == '・' } })
        }
    }

    @Test fun readingsCanBeHidden() {
        val words = testLibrary.words.filter { it.hasKanji }
        val quiz = Quiz(testLibrary, Random(5), Settings(answers = AnswerMode.CHOICE, quizReadings = false))
        // A listening question shows the reading only after it is answered, along with the word.
        words.map { quiz.question(it) }.filterIsInstance<Choice>().filter { it.listen == null }.forEach { assertEquals(null, it.reading) }
    }

    @Test fun lessonSizeFollowsSettings() {
        val s = Settings(wordsPerLesson = 15, itemsPerLesson = 3)
        assertEquals(15, s.lessonSize(Section.WORDS))
        assertEquals(3, s.lessonSize(Section.KANJI))
        assertEquals(1, s.lessonSize(Section.GRAMMAR))
        assertEquals(3, testLibrary.nextLesson(Section.KANJI, 3) { false }.size)
    }

    @Test fun audioKeys() {
        assertEquals(16, Audio.key("あ").length)
        assertFalse(Audio.word("箸", "はし") == Audio.word("橋", "はし"))
        assertEquals("明日手紙を書きます。", Audio.filled("明日手紙を＿＿。(書く)", "書きます"))
    }
}
