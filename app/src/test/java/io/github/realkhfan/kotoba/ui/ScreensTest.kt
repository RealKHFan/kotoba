package io.github.realkhfan.kotoba.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.realkhfan.kotoba.data.Backup
import io.github.realkhfan.kotoba.data.Choice
import io.github.realkhfan.kotoba.data.Item
import io.github.realkhfan.kotoba.data.Order
import io.github.realkhfan.kotoba.data.Progress
import io.github.realkhfan.kotoba.data.Question
import io.github.realkhfan.kotoba.data.Quiz
import io.github.realkhfan.kotoba.data.Section
import io.github.realkhfan.kotoba.data.Srs
import io.github.realkhfan.kotoba.data.Session
import io.github.realkhfan.kotoba.data.testLibrary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/**
 * Screenshots of the main screens at Pixel 8 Pro size. Run with ./gradlew recordRoborazziDebug and look at them.
 * SDK 30 has no wallpaper colors, so they show the app's own palette.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w448dp-h997dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val lib = testLibrary
    private val now = System.currentTimeMillis()
    private val hour = 3_600_000L

    /** Some of everything: mastered hiragana, due reviews, words at different levels. */
    private fun sample() = Progress(null).apply {
        val basic = lib.hiragana.take(46)
        learn(basic, now)
        basic.forEach { item -> repeat(7) { answer(item, true, now) } }
        learn(lib.hiragana.drop(46).take(25), now - 10 * hour)
        learn(lib.katakana.take(20), now - hour)
        learn(lib.words.take(60), now - hour)
        lib.words.take(30).forEach { item -> repeat(4) { answer(item, true, now) } }
        learn(lib.words.drop(60).take(10), now - 6 * hour)
        learn(lib.grammar.take(5), now - hour)
        learn(lib.kanji.take(14), now - 5 * hour)
        // A few words missed again and again (hard items), and some days of activity for the stats.
        lib.words.drop(60).take(3).forEach { item -> repeat(3) { answer(item, false, now - 6 * hour) } }
        for (d in 1..9) if (d != 4) learn(listOf(lib.katakana[20 + d]), now - d * 24 * hour)
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        // Pretend every clip exists so the play buttons show.
        val speaker = object : Speaker {
            override fun has(key: String?) = key != null
            override fun play(key: String?) {}
        }
        compose.setContent {
            KotobaTheme(dark = dark) { androidx.compose.runtime.CompositionLocalProvider(LocalSpeaker provides speaker) { content() } }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    /** A seed that makes the quiz start with the kind of question we want to show. */
    private fun seedFor(items: List<Item>, wanted: (Question) -> Boolean) =
        (0..500).first { s -> Random(s).let { r -> Session(items, Quiz(lib, r), r, null).current!!.let(wanted) } }

    @Test fun home() = shot("01-home") { HomeScreen(lib, sample(), now) {} }

    @Test fun homeDark() = shot("02-home-dark", dark = true) { HomeScreen(lib, sample(), now) {} }

    @Config(fontScale = 2f)
    @Test fun homeLargeFont() = shot("13-home-large-font") { HomeScreen(lib, sample(), now) {} }

    @Config(fontScale = 2f)
    @Test fun hiraganaLargeFont() = shot("14-hiragana-large-font") { SectionScreen(Section.HIRAGANA, lib, sample(), now, {}, {}) }

    @Test fun words() = shot("03-words") { SectionScreen(Section.WORDS, lib, sample(), now, {}, {}) }

    @Test fun word() = shot("04-word") { DetailScreen(lib.words.first { it.written == "食べる" }, lib, sample(), {}, {}) }

    @Test fun hiragana() = shot("05-hiragana") { SectionScreen(Section.HIRAGANA, lib, sample(), now, {}, {}) }

    @Test fun kanji() = shot("06-kanji") { DetailScreen(lib.kanji.first { it.char == "日" }, lib, sample(), {}, {}) }

    @Test fun grammar() = shot("07-grammar") { DetailScreen(lib.grammar.first { it.id == "te-imasu" }, lib, sample(), {}, {}) }

    @Test fun grammarList() = shot("08-grammar-list") { SectionScreen(Section.GRAMMAR, lib, sample(), now, {}, {}) }

    @Test fun lesson() = shot("09-lesson") { LessonScreen(Section.WORDS, lib, sample(), {}, {}) }

    @Test fun wordQuiz() {
        val items = listOf(lib.words.first { it.written == "図書館" })
        val seed = seedFor(items) { it is Choice && it.ask == "What does it mean?" && it.listen == null }
        shot("10-quiz-word") { QuizScreen("Reviews", items, lib, null, {}, {}, "", Random(seed)) }
    }

    @Test fun grammarQuizAnswered() {
        val g = lib.grammar.first { it.id == "te-imasu" }
        val seed = seedFor(listOf(g)) { it is Choice }
        val q = Random(seed).let { r -> Session(listOf(g), Quiz(lib, r), r, null).current as Choice }
        shot("11-quiz-grammar") { QuizScreen("Reviews", listOf(g), lib, null, {}, {}, "", Random(seed)) }
        compose.onNodeWithText(q.options[q.answer]).performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/11-quiz-grammar.png")
    }

    @Test fun sentenceOrder() {
        val s = lib.sentences.first { it.japanese == "電車で会社に行きます。" }
        val seed = seedFor(listOf(s)) { it is Order }
        val q = Random(seed).let { r -> Session(listOf(s), Quiz(lib, r), r, null).current as Order }
        shot("12-quiz-order") { QuizScreen("Reviews", listOf(s), lib, null, {}, {}, "", Random(seed)) }
        compose.onNodeWithText(s.chunks[0]).performClick()
        compose.onNodeWithText(s.chunks[1]).performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/12-quiz-order.png")
        check(q.tiles.size == s.chunks.size)
    }

    @Test fun settings() = shot("15-settings") {
        SettingsScreen(io.github.realkhfan.kotoba.data.SettingsStore(null), sample(), "0.2.0") {}
    }

    private fun backup() = RuntimeEnvironment.getApplication().let { Backup(it, it.getSharedPreferences("backup-test", 0)) }

    @Test fun backupQuestion() = shot("19-backup-question") {
        KotobaApp(lib, sample(), io.github.realkhfan.kotoba.data.SettingsStore(null), backup = backup())
    }

    @Test fun settingsBackup() {
        shot("20-settings-backup") { SettingsScreen(io.github.realkhfan.kotoba.data.SettingsStore(null), sample(), "0.3.0", backup()) {} }
        compose.onNodeWithText("Choose folder").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/20-settings-backup.png")
    }

    @Test fun writing() = shot("16-write") { WriteScreen("書", lib) {} }

    @Test fun stats() = shot("21-stats") { StatsScreen(lib, sample(), now, {}, {}) }

    @Test fun listeningQuiz() {
        val items = listOf(lib.words.first { it.written == "図書館" })
        val seed = seedFor(items) { it is Choice && it.listen != null }
        shot("22-quiz-listen") { QuizScreen("Reviews", items, lib, null, {}, {}, "", Random(seed)) }
    }

    @Test fun writingQuiz() {
        val items = listOf(lib.kanji.first { it.char == "書" })
        val seed = seedFor(items) { it is io.github.realkhfan.kotoba.data.Write }
        shot("23-quiz-write") { QuizScreen("Reviews", items, lib, null, {}, {}, "", Random(seed)) }
    }

    @Test fun typedMeaningOverruled() {
        val items = listOf(lib.words.first { it.written == "図書館" })
        val settings = io.github.realkhfan.kotoba.data.Settings(answers = io.github.realkhfan.kotoba.data.AnswerMode.TYPE, listening = false)
        val seed = (0..500).first { s ->
            Random(s).let { r -> (Session(items, Quiz(lib, r, settings), r, null).current as? io.github.realkhfan.kotoba.data.Typed)?.english == true }
        }
        compose.setContent {
            KotobaTheme(dark = false) {
                androidx.compose.runtime.CompositionLocalProvider(LocalSettings provides settings) {
                    QuizScreen("Reviews", items, lib, null, {}, {}, "", Random(seed))
                }
            }
        }
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("place with books")
        compose.onNodeWithText("Check").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/24-quiz-meaning.png")
        compose.onNodeWithText("I was right").assertExists()
    }

    @Test fun dontKnowShowsTheAnswerAndCountsAsWrong() {
        val items = listOf(lib.words.first { it.written == "図書館" })
        val settings = io.github.realkhfan.kotoba.data.Settings(answers = io.github.realkhfan.kotoba.data.AnswerMode.TYPE, listening = false)
        val seed = (0..500).first { s ->
            Random(s).let { r -> (Session(items, Quiz(lib, r, settings), r, null).current as? io.github.realkhfan.kotoba.data.Typed)?.english == true }
        }
        val graded = mutableListOf<Boolean>()
        compose.setContent {
            KotobaTheme(dark = false) {
                androidx.compose.runtime.CompositionLocalProvider(LocalSettings provides settings) {
                    QuizScreen("Reviews", items, lib, { _, right -> graded += right }, {}, {}, "", Random(seed))
                }
            }
        }
        compose.onNodeWithText("I don't know").performClick()
        compose.onNodeWithText("Here's the answer").assertExists()
        compose.onNodeWithText("library", substring = true).assertExists()
        compose.onNodeWithText("I was right").assertDoesNotExist()
        compose.onNodeWithText("I don't know").assertDoesNotExist()
        compose.onRoot().captureRoboImage("src/test/screenshots/25-quiz-dont-know.png")
        compose.onNodeWithText("Continue").performClick()
        assertEquals(listOf(false), graded)
        compose.onNodeWithText("I don't know").assertExists()
    }

    @Test fun kanaWithStrokes() =shot("17-kana") { DetailScreen(lib.hiragana.first { it.char == "あ" }, lib, sample(), {}, {}) }

    @Test fun typedQuiz() {
        val items = listOf(lib.words.first { it.written == "図書館" })
        val settings = io.github.realkhfan.kotoba.data.Settings(answers = io.github.realkhfan.kotoba.data.AnswerMode.TYPE)
        val seed = (0..500).first { s ->
            Random(s).let { r -> (Session(items, Quiz(lib, r, settings), r, null).current as? io.github.realkhfan.kotoba.data.Typed)?.ask == "Type it in Japanese" }
        }
        compose.setContent {
            KotobaTheme(dark = false) {
                androidx.compose.runtime.CompositionLocalProvider(LocalSettings provides settings) {
                    QuizScreen("Reviews", items, lib, null, {}, {}, "", Random(seed))
                }
            }
        }
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("toshokan")
        compose.onRoot().captureRoboImage("src/test/screenshots/18-quiz-typed.png")
    }
    /** Every N5 item known for a week: the level card offers the exam. */
    private fun readyForN5() = Progress(null).apply {
        val n5 = lib.all.filter { it.level == 5 }
        learn(n5, now - 30 * 24 * hour)
        n5.forEach { item -> repeat(Srs.WEEK_LEVEL - 1) { answer(item, true, now - 20 * 24 * hour) } }
        learn(lib.words.filter { it.level == 4 }.take(20), now - hour)
    }

    @Test fun homeExamReady() = shot("26-home-exam-ready") { HomeScreen(lib, readyForN5(), now) {} }

    @Test fun wordsLockedLevel() {
        shot("27-words-n4-locked") { SectionScreen(Section.WORDS, lib, sample(), now, {}, {}) }
        compose.onNodeWithText("N4").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/27-words-n4-locked.png")
    }

    @Test fun examIntro() = shot("28-exam-intro") { ExamScreen(5, lib, readyForN5(), {}, { now }, 1L) }

    @Test fun examQuestions() {
        val qs = io.github.realkhfan.kotoba.data.Exam.make(lib, 5, Random(1L))
        shot("29-exam-kanji") { ExamScreen(5, lib, readyForN5(), {}, { now }, 1L) }
        compose.onNodeWithText("Start the exam").performClick()
        compose.onNodeWithText("2  ${qs[0].options[1]}").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/29-exam-kanji.png")
        val reading = qs.indexOfFirst { it.part == io.github.realkhfan.kotoba.data.Part.READING }
        val listening = qs.indexOfFirst { it.part == io.github.realkhfan.kotoba.data.Part.LISTENING }
        repeat(reading) { compose.onNodeWithText("Next").performClick() }
        compose.onRoot().captureRoboImage("src/test/screenshots/30-exam-reading.png")
        repeat(listening - reading) { compose.onNodeWithText("Next").performClick() }
        compose.onRoot().captureRoboImage("src/test/screenshots/31-exam-listening.png")
    }

    /** Every exam passed: the level card says so, and every level's lessons are open. */
    private fun allPassed() = sample().apply {
        io.github.realkhfan.kotoba.data.JLPT_LEVELS.forEachIndexed { i, level ->
            recordExam(level, io.github.realkhfan.kotoba.data.ExamResult(now - (10 - i) * 24 * hour, true, listOf(55, 50, 48)))
        }
    }

    @Test fun homeAllPassed() {
        shot("33-home-all-passed") { HomeScreen(lib, allPassed(), now) {} }
        compose.onNodeWithText("N2 passed · every level done").assertExists()
        compose.onNodeWithText("Take the N2 exam", substring = true).assertDoesNotExist()
    }

    @Test fun examIntroN2() = shot("34-exam-n2-intro") { ExamScreen(2, lib, allPassed(), {}, { now }, 1L) }

    /** Shows [content] with a speaker that counts what it plays. */
    private fun show(played: MutableList<String?> = mutableListOf(), content: @Composable () -> Unit) {
        val speaker = object : Speaker {
            override fun has(key: String?) = key != null
            override fun play(key: String?) { played += key }
        }
        compose.setContent { KotobaTheme { androidx.compose.runtime.CompositionLocalProvider(LocalSpeaker provides speaker) { content() } } }
    }

    @Test fun timeRunningOutWithTheFinishDialogOpenScoresOnce() {
        var t = now
        val progress = Progress(null)
        val qs = io.github.realkhfan.kotoba.data.Exam.make(lib, 2, Random(1L))
        show { ExamScreen(2, lib, progress, {}, { t }, 1L) }
        compose.onNodeWithText("Start the exam").performClick()
        compose.onNodeWithText("N2 exam · 55:00 left").assertExists()
        repeat(qs.size - 1) { compose.onNodeWithText("Next").performClick() }
        compose.onNodeWithText("Finish").performClick()
        compose.onNodeWithText("${qs.size} questions have no answer yet. They count as wrong.").assertExists()
        t += 55 * 60_000L
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNodeWithText("Finish the exam?").assertDoesNotExist()
        compose.onNodeWithText("Done").assertExists()
        val result = progress.exam(2)!!
        assertEquals(false, result.passed)
        assertEquals(listOf(0, 0, 0), result.parts)
        assertEquals(t, result.time)
    }

    @Test fun leavingTheExamDoesNotCount() {
        var closed = 0
        val progress = Progress(null)
        show { ExamScreen(5, lib, progress, { closed++ }, { now }, 1L) }
        compose.onNodeWithText("Start the exam").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Leave the exam?").assertExists()
        compose.onNodeWithText("Keep going").performClick()
        compose.onNodeWithText("Leave the exam?").assertDoesNotExist()
        assertEquals(0, closed)
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Leave").performClick()
        assertEquals(1, closed)
        assertEquals(null, progress.exam(5))
    }

    @Test fun aListeningClipPlaysOnceByItselfAndOnceMoreOnRequest() {
        val played = mutableListOf<String?>()
        val qs = io.github.realkhfan.kotoba.data.Exam.make(lib, 4, Random(1L))
        val listening = qs.indexOfFirst { it.part == io.github.realkhfan.kotoba.data.Part.LISTENING }
        show(played) { ExamScreen(4, lib, Progress(null), {}, { now }, 1L) }
        compose.onNodeWithText("Start the exam").performClick()
        repeat(listening) { compose.onNodeWithText("Next").performClick() }
        compose.waitForIdle()
        assertEquals(listOf(qs[listening].clip), played)
        compose.onNodeWithText("Play again (1 left)").performClick()
        compose.onNodeWithText("Played twice").assertExists()
        // Going back and forth doesn't play it again by itself.
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        assertEquals(2, played.size)
    }

    @Test fun passingTheLastExamSaysSo() {
        val spec = io.github.realkhfan.kotoba.data.ExamSpec.of(2)
        val qs = io.github.realkhfan.kotoba.data.Exam.make(lib, 2, Random(3L))
        val answers = qs.map { it.answer }
        val result = io.github.realkhfan.kotoba.data.Exam.score(spec, qs, answers, now)
        show { androidx.compose.foundation.layout.Column { ExamResultView(spec, qs, answers.toIntArray(), result) {} } }
        compose.onNodeWithText("That was the last level: every exam Kotoba has is passed.").assertExists()
    }

    @Test fun grammarN2() = shot("35-grammar-n2") { DetailScreen(lib.grammar.first { it.id == "dokoroka" }, lib, sample(), {}, {}) }

    @Test fun kanjiN2() {
        shot("36-kanji-n2") { DetailScreen(lib.kanji.first { it.char == "響" }, lib, sample(), {}, {}) }
        compose.onNodeWithText("echo; resound").assertExists()
    }

    @Test fun sentenceN2ListsItsWords() {
        val s = lib.sentences.first { it.level == 2 && it.japanese.startsWith("新しい企画") }
        shot("37-sentence-n2") { DetailScreen(s, lib, sample(), {}, {}) }
        compose.onNodeWithText("企画（きかく）").assertExists()
    }

    @Test fun homeCountsMatchTheSectionScreens() {
        // The home cards count in one pass; each must match what its section screen shows.
        val progress = sample()
        show { HomeScreen(lib, progress, now) {} }
        val words = progress.stats(lib.words, now)
        compose.onNodeWithText("%,d / %,d learned".format(words.learned, words.total), substring = true).assertExists()
    }

    @Test fun examResult() {
        val spec = io.github.realkhfan.kotoba.data.ExamSpec.of(5)
        val qs = io.github.realkhfan.kotoba.data.Exam.make(lib, 5, Random(2L))
        // Mostly right, two vocabulary and one listening question missed.
        val answers = qs.mapIndexed { i, q -> if (i in setOf(1, 5) || i == qs.lastIndex) (q.answer + 1) % q.options.size else q.answer }
        val result = io.github.realkhfan.kotoba.data.Exam.score(spec, qs, answers, now)
        shot("32-exam-result") {
            androidx.compose.foundation.layout.Column { ExamResultView(spec, qs, answers.toIntArray(), result) {} }
        }
    }
}
