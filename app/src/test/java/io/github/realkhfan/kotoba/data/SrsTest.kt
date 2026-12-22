package io.github.realkhfan.kotoba.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SrsTest {
    private val hour = 3_600_000L

    @Test fun levelsGoUpAndDown() {
        val start = Srs.learned(0)
        assertEquals(SrsState(1, 4 * hour), start)
        val up = Srs.answer(start, true, 10 * hour)
        assertEquals(SrsState(2, 18 * hour), up)
        assertEquals(1, Srs.answer(up, false, 0).level)
        assertEquals(4, Srs.answer(SrsState(6, 0), false, 0).level)
        assertEquals(Srs.MAX_LEVEL, Srs.answer(SrsState(Srs.MAX_LEVEL, 0), true, 0).level)
    }

    @Test fun stages() {
        assertEquals(Stage.NEW, Srs.stage(null))
        assertEquals(Stage.LEARNING, Srs.stage(SrsState(4, 0)))
        assertEquals(Stage.KNOWN, Srs.stage(SrsState(5, 0)))
        assertEquals(Stage.MASTERED, Srs.stage(SrsState(8, 0)))
    }

    @Test fun encodeDecodeRoundTrip() {
        val states = mapOf("w:食べる|たべる" to SrsState(3, 123L), "h:あ" to SrsState(9, 456L))
        assertEquals(states, Progress.decode(Progress.encode(states)))
    }

    @Test fun decodeSkipsDamagedLines() {
        val text = "# kotoba progress 1\nh:あ\t2\t100\nbroken line\nh:い\t99\t5\nh:う\tx\t5\nh:え\t1\t7\n"
        assertEquals(mapOf("h:あ" to SrsState(2, 100), "h:え" to SrsState(1, 7)), Progress.decode(text))
    }

    @get:Rule val tmp = TemporaryFolder()

    @Test fun progressIsSavedAndLoaded() {
        val file = File(tmp.root, "progress.tsv")
        val items = testLibrary.hiragana.take(3)
        Progress(file) { it.run() }.apply {
            learn(items, 1000)
            answer(items[0], true, 2000)
        }
        val reloaded = Progress(file) { it.run() }.apply { load() }
        assertEquals(2, reloaded[items[0].key]?.level)
        assertEquals(1, reloaded[items[1].key]?.level)
        assertNull(reloaded[testLibrary.hiragana[5].key])
        assertTrue(File(tmp.root, "progress.tsv.tmp").exists().not())
    }

    @Test fun quickChangesInARowAreWrittenOnceWithTheLatestState() {
        val file = File(tmp.root, "progress.tsv")
        val queue = ArrayDeque<Runnable>()
        val copies = mutableListOf<String>()
        val p = Progress(file) { queue.addLast(it) }
        p.copyTo = { copies += it }
        val items = testLibrary.words.take(3)
        p.learn(items, 1000)
        p.answer(items[0], true, 2000)
        p.answer(items[1], false, 3000)
        assertEquals(3, queue.size)
        while (queue.isNotEmpty()) queue.removeFirst().run()
        // Only the last queued save wrote, and it holds all three changes.
        assertEquals(1, p.writes)
        assertEquals(p.text(), file.readText())
        assertEquals(listOf(p.text()), copies)
        val back = Progress(file) { it.run() }.apply { load() }
        assertEquals(2, back[items[0].key]!!.level)
        assertEquals(1, back[items[1].key]!!.misses)
    }

    @Test fun aSaveStillWritesWhatChangedBeforeIt() {
        // Changes after a save is queued but before it runs are in the file once the queue is done.
        val file = File(tmp.root, "progress.tsv")
        val queue = ArrayDeque<Runnable>()
        val p = Progress(file) { queue.addLast(it) }
        val item = testLibrary.words.first()
        p.learn(listOf(item), 1000)
        queue.removeFirst().run()
        assertEquals(1, p.writes)
        p.answer(item, true, 2000)
        p.recordExam(5, ExamResult(3000, false, listOf(10, 10)))
        while (queue.isNotEmpty()) queue.removeFirst().run()
        assertEquals(2, p.writes)
        val back = Progress(file) { it.run() }.apply { load() }
        assertEquals(2, back[item.key]!!.level)
        assertEquals(ExamResult(3000, false, listOf(10, 10)), back.exam(5))
    }

    @Test fun nothingIsCopiedAfterAReset() {
        val file = File(tmp.root, "progress.tsv")
        val copies = mutableListOf<String>()
        val p = Progress(file) { it.run() }
        p.copyTo = { copies += it }
        p.learn(testLibrary.words.take(2), 0)
        p.copyNow()
        assertEquals(2, copies.size)
        p.reset()
        p.copyNow()
        assertEquals(2, copies.size)
        assertEquals(Progress.decode(file.readText()), emptyMap<String, SrsState>())
    }

    @Test fun overviewCountsTheSameAsTheSeparateCounts() {
        val p = Progress(null) { it.run() }
        val day = 24 * 3_600_000L
        val now = 50 * day
        val r = kotlin.random.Random(4)
        // A mix of levels, due and not due, some hard, some mastered.
        val items = testLibrary.all.shuffled(r).take(800)
        p.learn(items, now - 2 * day)
        items.forEach { item ->
            repeat(r.nextInt(10)) { p.answer(item, r.nextInt(4) > 0, now - r.nextLong(3 * day) + r.nextLong(4 * day)) }
        }
        repeat(3) { pass ->
            val o = p.overview(testLibrary, now)
            assertEquals("pass $pass", p.stats(testLibrary.all, now), o.all)
            Section.entries.forEach { assertEquals("$it", p.stats(testLibrary.items(it), now), o.sections.getValue(it)) }
            assertEquals(p.nextDue(testLibrary.all, now), o.nextDue)
            assertEquals(p.hard(testLibrary.all).size, o.hard)
            p.recordExam(JLPT_LEVELS[pass], ExamResult(pass.toLong(), true, listOf(60, 60, 60)))
        }
    }

    @Test fun statsAndDue() {
        val p = Progress(null)
        val items = testLibrary.hiragana.take(4)
        p.learn(items.take(2), 0)
        p.answer(items[0], true, 0) // level 2, due in 8 h
        val stats = p.stats(items, 5 * hour)
        assertEquals(Stats(4, 2, 1, 0), stats)
        assertEquals(listOf(items[1]), p.due(items, 5 * hour))
        assertEquals(8 * hour, p.nextDue(items, 5 * hour))
    }

    @Test fun missesMakeAnItemHardUntilItIsKnown() {
        var s = Srs.learned(0)
        repeat(3) { s = Srs.answer(s, false, 0) }
        assertEquals(3, s.misses)
        assertTrue(Srs.isHard(s))
        repeat(3) { s = Srs.answer(s, true, 0) }
        assertEquals(4, s.level)
        assertTrue(Srs.isHard(s))
        s = Srs.answer(s, true, 0)
        assertTrue(!Srs.isHard(s)) // level 5 is Known
    }

    @Test fun missesAndDaysSurviveTheFileAndOldFilesStillLoad() {
        val states = mapOf("h:あ" to SrsState(3, 123L, 2))
        val days = mapOf("2026-11-05" to Day(12, 10, 5))
        val text = Progress.encode(states, days)
        assertEquals(states, Progress.decode(text))
        assertEquals(days, Progress.decodeDays(text))
        assertEquals(mapOf("h:い" to SrsState(2, 7L, 0)), Progress.decode("# kotoba progress 1\nh:い\t2\t7\n"))
        assertEquals(emptyMap<String, Day>(), Progress.decodeDays("@day\tnot-a-date\t1\t1\t1\n@day\t2026-11-05\t-1\t0\t0\n"))
    }

    @Test fun streakAndForecast() {
        val zone = java.time.ZoneOffset.UTC
        val day = 86_400_000L
        val today = 20_000 * day + 3_600_000L // 01:00 on some day
        val p = Progress(null, zone)
        val items = testLibrary.hiragana.take(3)
        p.learn(items.take(1), today - 2 * day)
        p.learn(items.drop(1).take(1), today - day)
        assertEquals(2, p.streak(today)) // nothing yet today, so the streak still counts up to yesterday
        p.learn(items.drop(2), today)
        assertEquals(3, p.streak(today))
        assertEquals(0, p.streak(today + 2 * day)) // a missed day breaks it
        val f = p.forecast(items, today)
        assertEquals(7, f.size)
        assertEquals(3, f.sum()) // all three are due within 4 hours of learning, today or the overdue ones
        assertEquals(Day(0, 0, 1), p.day(p.date(today)))
    }
    @Test fun aWeekOnceCountsAsKnownEvenAfterAMiss() {
        val p = Progress(null) { it.run() }
        val item = testLibrary.hiragana.first()
        p.learn(listOf(item), 0)
        repeat(Srs.WEEK_LEVEL - 2) { p.answer(item, true, 0) }
        assertFalse(p.isKnown(item.key))
        p.answer(item, true, 0)
        assertTrue(p.isKnown(item.key))
        p.answer(item, false, 0) // down two levels, but it was known for a week once
        assertTrue(p[item.key]!!.level < Srs.WEEK_LEVEL)
        assertTrue(p.isKnown(item.key))
        assertEquals(LevelStatus(5, 1, 1, 1), p.levelStatus(listOf(item), 5))
    }

    @Test fun levelsOpenOneExamAtATime() {
        val p = Progress(null) { it.run() }
        val n4 = testLibrary.words.first { it.level == 4 }
        val n5 = testLibrary.words.first { it.level == 5 }
        assertEquals(5, p.unlocked)
        p.learn(listOf(n4, n5), 0)
        assertEquals(listOf(n5), p.due(listOf(n4, n5), Long.MAX_VALUE)) // N4 reviews wait for the N5 exam
        assertEquals(1, p.stats(listOf(n4, n5), Long.MAX_VALUE).due)
        p.recordExam(5, ExamResult(1, false, listOf(70, 30)))
        assertEquals(5, p.unlocked)
        p.recordExam(5, ExamResult(2, true, listOf(100, 50)))
        assertEquals(4, p.unlocked)
        p.recordExam(5, ExamResult(3, false, listOf(0, 0)))
        assertTrue("a pass stays a pass", p.exam(5)!!.passed)
        assertEquals(listOf(n4, n5), p.due(listOf(n4, n5), Long.MAX_VALUE))
        assertEquals(setOf(5, 4), testLibrary.all.filter(p::isOpen).map { it.level }.toSet())
        p.reset()
        assertEquals(5, p.unlocked)
        assertTrue(testLibrary.nextLesson(Section.WORDS, 1000, open = p::isOpen) { false }.all { it.level == 5 })
    }

    @Test fun passingTheN2ExamOpensEveryLevelAndEndsTheWay() {
        val p = Progress(null) { it.run() }
        for (level in JLPT_LEVELS) {
            assertEquals(level, p.unlocked)
            assertFalse(p.allPassed)
            p.recordExam(level, ExamResult(level.toLong(), true, listOf(60, 60, 60)))
        }
        assertEquals(Progress.ALL_PASSED, p.unlocked)
        assertTrue(p.allPassed)
        assertTrue(testLibrary.all.all(p::isOpen))
        // N2 items are due like any other now, and a later failed try doesn't close anything again.
        val n2 = testLibrary.words.first { it.level == 2 }
        p.learn(listOf(n2), 0)
        assertEquals(listOf(n2), p.due(listOf(n2), Long.MAX_VALUE))
        p.recordExam(2, ExamResult(9, false, listOf(0, 0, 0)))
        assertTrue(p.allPassed)
    }

    @Test fun anEasierLevelNotPassedKeepsTheHarderOnesShut() {
        // Only possible with an edited file, but the levels must still open strictly in order.
        val p = Progress(null) { it.run() }
        p.recordExam(4, ExamResult(1, true, listOf(100, 50)))
        p.recordExam(3, ExamResult(2, true, listOf(60, 60, 60)))
        assertEquals(5, p.unlocked)
        assertFalse(testLibrary.words.first { it.level == 4 }.let(p::isOpen))
        p.recordExam(5, ExamResult(3, true, listOf(100, 50)))
        assertEquals(2, p.unlocked)
    }

    @Test fun dueStatsNextDueAndForecastOnlyCountOpenLevels() {
        val p = Progress(null) { it.run() }
        val day = 24 * 3_600_000L
        val now = 100 * day
        val items = JLPT_LEVELS.map { level -> testLibrary.words.first { it.level == level } }
        p.learn(items, now - day) // all due now
        val later = JLPT_LEVELS.map { level -> testLibrary.kanji.first { it.level == level } }
        p.learn(later, now + 2 * day) // due in two days
        val all = items + later
        for ((i, level) in JLPT_LEVELS.withIndex()) {
            val open = JLPT_LEVELS.take(i + 1)
            assertEquals("N$level", items.filter { it.level in open }, p.due(all, now))
            assertEquals("N$level", open.size, p.stats(all, now).due)
            assertEquals("N$level", all.size, p.stats(all, now).learned)
            assertEquals("N$level", open.size, p.forecast(all, now)[0])
            assertEquals("N$level", open.size, p.forecast(all, now).sum() - p.forecast(all, now)[0])
            assertEquals("N$level", p[later[0].key]!!.due, p.nextDue(all, now))
            p.recordExam(level, ExamResult(i.toLong(), true, listOf(60, 60, 60)))
        }
        assertEquals(items, p.due(all, now))
        assertEquals(null, p.nextDue(items, now))
    }

    @Test fun levelStatusCountsOnlyItsOwnLevel() {
        val p = Progress(null) { it.run() }
        val n2 = testLibrary.all.filter { it.level == 2 }
        val status = p.levelStatus(testLibrary.all, 2)
        assertEquals(LevelStatus(2, n2.size, 0, 0), status)
        assertFalse(status.ready)
        p.learn(n2.take(3), 0)
        n2.take(3).forEach { item -> repeat(Srs.WEEK_LEVEL - 1) { p.answer(item, true, 0) } }
        assertEquals(LevelStatus(2, n2.size, 3, 3), p.levelStatus(testLibrary.all, 2))
        assertTrue(p.levelStatus(n2.take(3), 2).ready)
    }

    @Test fun knownItemsAndExamsSurviveTheFileAndTheBackup() {
        val states = mapOf("h:あ" to SrsState(4, 10, 1))
        val exams = mapOf(5 to ExamResult(123, true, listOf(101, 44)), 4 to ExamResult(456, false, listOf(60, 12)))
        val text = Progress.encode(states, emptyMap(), setOf("h:あ"), exams)
        assertEquals(states, Progress.decode(text))
        assertEquals(setOf("h:あ"), Progress.decodeKnown(text))
        assertEquals(exams, Progress.decodeExams(text))
        val found = Backup.parse(text.toByteArray())!!
        assertEquals(exams, found.exams)
        assertEquals(setOf("h:あ"), found.known)
        // Lines older versions wrote still load, and damaged exam lines are skipped.
        assertTrue(Progress.decodeExams("@exam\t5\tx\t1\t1,2\n@exam\t9\t1\t1\t1").isEmpty())
    }
}
