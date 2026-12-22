package io.github.realkhfan.kotoba.data

import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** Spaced-repetition state of one learned item: level 1..9, when it is due again, and how often it was missed in reviews. */
data class SrsState(val level: Int, val due: Long, val misses: Int = 0)

enum class Stage(val label: String) { NEW("New"), LEARNING("Learning"), KNOWN("Known"), MASTERED("Mastered") }

object Srs {
    const val MAX_LEVEL = 9
    /** The level whose wait is one week: an item that got here once counts as known for the level exam. */
    const val WEEK_LEVEL = 6
    private const val HOUR = 3_600_000L
    // Wait after reaching each level: 4 h, 8 h, 1 d, 2 d, 4 d, 1 w, 2 w, 1 month, 4 months.
    private val waitHours = longArrayOf(0, 4, 8, 24, 48, 96, 168, 336, 720, 2880)

    fun learned(now: Long) = SrsState(1, now + waitHours[1] * HOUR)

    /** A right answer moves up one level; a wrong one drops two (never below 1) and counts as a miss. */
    fun answer(s: SrsState, correct: Boolean, now: Long): SrsState {
        val level = if (correct) minOf(s.level + 1, MAX_LEVEL) else maxOf(1, s.level - 2)
        return SrsState(level, now + waitHours[level] * HOUR, if (correct) s.misses else s.misses + 1)
    }

    fun stage(s: SrsState?): Stage = when {
        s == null -> Stage.NEW
        s.level <= 4 -> Stage.LEARNING
        s.level <= 7 -> Stage.KNOWN
        else -> Stage.MASTERED
    }

    /** Missed three times or more and not known yet: worth extra practice. Reaching Known takes it off the list. */
    fun isHard(s: SrsState?) = s != null && s.misses >= 3 && stage(s) == Stage.LEARNING
}

/** What [Progress.overview] counts for the home screen. */
data class Overview(val all: Stats, val sections: Map<Section, Stats>, val nextDue: Long?, val hard: Int)

data class Stats(val total: Int, val learned: Int, val due: Int, val mastered: Int)

/** One try at a level exam: when, whether it passed, and the score of each scored part (see [ExamSpec]). */
data class ExamResult(val time: Long, val passed: Boolean, val parts: List<Int>) {
    val total get() = parts.sum()
}

/** How far one JLPT level is: its items, how many are learned, and how many reached the one-week step at least once. */
data class LevelStatus(val level: Int, val total: Int, val learned: Int, val known: Int) {
    val ready get() = total > 0 && known == total
}

/** What happened on one day: reviews answered (and how many right the first time), new items learned. */
data class Day(val reviews: Int = 0, val right: Int = 0, val learned: Int = 0) {
    val active get() = reviews + learned > 0
}

/**
 * Learning progress, kept in one small text file. Changes are written in the background,
 * through a temp file and an atomic rename, so a crash can't leave half a file.
 * [file] null keeps everything in memory (tests and previews).
 */
class Progress(
    private val file: File?,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val io: Executor = Executors.newSingleThreadExecutor(),
) {
    private val states = mutableStateMapOf<String, SrsState>()
    private val days = mutableStateMapOf<String, Day>()
    // Items that reached the one-week step at least once. A miss later doesn't take that back.
    private val known = mutableStateMapOf<String, Boolean>()
    private val exams = mutableStateMapOf<Int, ExamResult>()

    /** Called on the writer thread with the file's text after each save, to keep a copy elsewhere (see [Backup]). */
    @Volatile var copyTo: ((String) -> Unit)? = null

    operator fun get(key: String): SrsState? = states[key]
    fun isLearned(key: String) = key in states
    val learnedCount get() = states.size
    fun snapshot(): Map<String, SrsState> = states.toMap()

    fun load() {
        val f = file?.takeIf { it.exists() } ?: return
        try {
            val text = f.readText()
            states.putAll(decode(text))
            days.putAll(decodeDays(text))
            decodeKnown(text).forEach { known[it] = true }
            exams.putAll(decodeExams(text))
        } catch (e: IOException) {
            // Keep the unreadable file aside instead of overwriting it on the next save.
            f.renameTo(File(f.parentFile, f.name + ".unreadable"))
        }
    }

    fun date(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    fun day(date: LocalDate): Day = days[date.toString()] ?: Day()
    private fun record(now: Long, change: (Day) -> Day) {
        val key = date(now).toString()
        days[key] = change(days[key] ?: Day())
    }

    fun learn(items: List<Item>, now: Long) {
        items.forEach { states[it.key] = Srs.learned(now) }
        record(now) { it.copy(learned = it.learned + items.size) }
        save()
    }

    fun answer(item: Item, correct: Boolean, now: Long) {
        val s = states[item.key] ?: return
        val next = Srs.answer(s, correct, now)
        states[item.key] = next
        if (next.level >= Srs.WEEK_LEVEL) known[item.key] = true
        record(now) { it.copy(reviews = it.reviews + 1, right = it.right + if (correct) 1 else 0) }
        save()
    }

    /** Reached the one-week step at least once (items from before 0.5.0 count if they are there now). */
    fun isKnown(key: String) = known[key] == true || (states[key]?.level ?: 0) >= Srs.WEEK_LEVEL

    fun exam(level: Int): ExamResult? = exams[level]

    /**
     * The easiest level not passed yet: lessons and reviews are open for it and everything easier. N5 first, N2
     * after N3. Once the N2 exam is passed it is [ALL_PASSED], and every level is open.
     */
    val unlocked: Int get() = JLPT_LEVELS.firstOrNull { exams[it]?.passed != true } ?: ALL_PASSED

    val allPassed get() = unlocked == ALL_PASSED

    fun isOpen(item: Item) = item.level >= unlocked

    /** A passed exam stays passed: a later try can't take it back. */
    fun recordExam(level: Int, result: ExamResult) {
        if (exams[level]?.passed == true) return
        exams[level] = result
        save()
    }

    fun levelStatus(items: List<Item>, level: Int): LevelStatus {
        val mine = items.filter { it.level == level }
        return LevelStatus(level, mine.size, mine.count { it.key in states }, mine.count { isKnown(it.key) })
    }

    /** Forgets everything learned (the day log and exams too). */
    fun reset() {
        states.clear()
        days.clear()
        known.clear()
        exams.clear()
        save()
    }

    /** Replaces everything with what a backup holds. */
    fun replaceAll(
        restored: Map<String, SrsState>,
        restoredDays: Map<String, Day> = emptyMap(),
        restoredKnown: Set<String> = emptySet(),
        restoredExams: Map<Int, ExamResult> = emptyMap(),
    ) {
        states.clear()
        states.putAll(restored)
        days.clear()
        days.putAll(restoredDays)
        known.clear()
        restoredKnown.forEach { known[it] = true }
        exams.clear()
        exams.putAll(restoredExams)
        save()
    }

    // The maps' current contents: SnapshotStateMap.toMap() hands out its immutable copy without copying.
    private class Contents(val states: Map<String, SrsState>, val days: Map<String, Day>, val known: Set<String>, val exams: Map<Int, ExamResult>) {
        fun text() = encode(states, days, known, exams)
    }

    private fun contents() = Contents(states.toMap(), days.toMap(), known.toMap().keys, exams.toMap())

    /** The progress file's text as it would be saved now. */
    fun text(): String = contents().text()

    /** Copies the current progress now, e.g. into a newly chosen backup folder or after a settings change. */
    fun copyNow() {
        val now = contents()
        if (now.states.isNotEmpty()) io.execute { copyTo?.invoke(now.text()) }
    }

    // The lists below run over every item on each screen update, so the open level is looked up once per call.

    /** Due items of open levels; items of a level not unlocked yet wait. */
    fun due(items: List<Item>, now: Long): List<Item> {
        val open = unlocked
        return items.filter { item -> item.level >= open && states[item.key]?.let { it.due <= now } == true }
    }

    fun hard(items: List<Item>): List<Item> {
        val open = unlocked
        return items.filter { it.level >= open && Srs.isHard(states[it.key]) }
    }

    /** Counts of [items]; due only counts open levels. */
    fun stats(items: List<Item>, now: Long): Stats {
        val open = unlocked
        var learned = 0; var due = 0; var mastered = 0
        for (item in items) {
            val s = states[item.key] ?: continue
            learned++
            if (s.due <= now && item.level >= open) due++
            if (Srs.stage(s) == Stage.MASTERED) mastered++
        }
        return Stats(items.size, learned, due, mastered)
    }

    /**
     * Everything the home screen shows, in one pass over every item instead of one per card: counts for all
     * items and per section, the next due time and the number of hard items (both of open levels only).
     */
    fun overview(library: Library, now: Long): Overview {
        val open = unlocked
        var next: Long? = null
        var hard = 0
        val sections = Section.entries.associateWith { section ->
            val items = library.items(section)
            var learned = 0; var due = 0; var mastered = 0
            for (item in items) {
                val s = states[item.key] ?: continue
                learned++
                if (Srs.stage(s) == Stage.MASTERED) mastered++
                if (item.level < open) continue
                if (s.due <= now) due++ else if (next == null || s.due < next!!) next = s.due
                if (Srs.isHard(s)) hard++
            }
            Stats(items.size, learned, due, mastered)
        }
        val all = Stats(sections.values.sumOf { it.total }, sections.values.sumOf { it.learned }, sections.values.sumOf { it.due }, sections.values.sumOf { it.mastered })
        return Overview(all, sections, next, hard)
    }

    /** The earliest due time still in the future among the open [items], or null. */
    fun nextDue(items: List<Item>, now: Long): Long? {
        val open = unlocked
        var next: Long? = null
        for (item in items) {
            if (item.level < open) continue
            val due = states[item.key]?.due ?: continue
            if (due > now && (next == null || due < next)) next = due
        }
        return next
    }

    /** Reviews of the open [items] due on each of the next [count] days; today includes everything already due. */
    fun forecast(items: List<Item>, now: Long, count: Int = 7): List<Int> {
        val open = unlocked
        val today = date(now).toEpochDay()
        val out = IntArray(count)
        for (item in items) {
            if (item.level < open) continue
            val s = states[item.key] ?: continue
            val offset = (date(s.due).toEpochDay() - today).toInt().coerceAtLeast(0)
            if (offset < count) out[offset]++
        }
        return out.toList()
    }

    /** Days in a row with a lesson or review, counting today only once something was done today. */
    fun streak(now: Long): Int {
        var d = date(now)
        if (!day(d).active) d = d.minusDays(1)
        var n = 0
        while (day(d).active) { n++; d = d.minusDays(1) }
        return n
    }

    // Counts saves, so a save that a newer one has overtaken in the queue is skipped: the newer one writes it all.
    private val saves = AtomicLong()

    /** Number of times the file was actually written (tests check that queued saves are merged). */
    @Volatile var writes = 0
        private set

    /**
     * Writes the file on the writer thread. Turning thousands of items into text happens there too, so an answer
     * never waits for it; quick answers in a row are written once.
     */
    private fun save() {
        val f = file ?: return
        val now = contents()
        val number = saves.incrementAndGet()
        io.execute {
            if (number != saves.get()) return@execute
            val text = now.text()
            writeAtomic(f, text)
            writes++
            // Nothing learned (after a reset) isn't copied, so the backup can still undo a reset until the next lesson.
            if (now.states.isNotEmpty()) copyTo?.invoke(text)
        }
    }

    companion object {
        /** What [unlocked] is once every level's exam is passed: lower than every level, so all are open. */
        const val ALL_PASSED = 1
        const val HEADER_PREFIX = "# kotoba progress"
        private const val HEADER = "$HEADER_PREFIX 2"
        private const val DAY = "@day"
        private const val KNOWN = "@known"
        private const val EXAM = "@exam"

        /**
         * One line per item (key, level, due, misses), then one "@day" line per day with activity, "@known" lines
         * for items that reached the one-week step, and one "@exam" line per level tried (time, passed, part scores).
         * Older versions skip the "@" lines they don't know.
         */
        fun encode(
            states: Map<String, SrsState>,
            days: Map<String, Day> = emptyMap(),
            known: Set<String> = emptySet(),
            exams: Map<Int, ExamResult> = emptyMap(),
        ): String =
            (listOf(HEADER) +
                states.entries.sortedBy { it.key }.map { (k, s) -> "$k\t${s.level}\t${s.due}\t${s.misses}" } +
                days.entries.filter { it.value.active }.sortedBy { it.key }.map { (d, v) -> "$DAY\t$d\t${v.reviews}\t${v.right}\t${v.learned}" } +
                known.sorted().map { "$KNOWN\t$it" } +
                exams.entries.sortedByDescending { it.key }.map { (level, e) ->
                    "$EXAM\t$level\t${e.time}\t${if (e.passed) 1 else 0}\t${e.parts.joinToString(",")}"
                })
                .joinToString("\n", postfix = "\n")

        fun decodeKnown(text: String): Set<String> = text.lineSequence().map { it.split('\t') }
            .filter { it.size == 2 && it[0] == KNOWN && it[1].isNotEmpty() }.map { it[1] }.toSet()

        fun decodeExams(text: String): Map<Int, ExamResult> = text.lineSequence().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size != 5 || f[0] != EXAM) return@mapNotNull null
            val level = f[1].toIntOrNull()?.takeIf { it in 1..5 } ?: return@mapNotNull null
            val time = f[2].toLongOrNull() ?: return@mapNotNull null
            val parts = f[4].split(',').map { it.toIntOrNull()?.takeIf { p -> p in 0..120 } ?: return@mapNotNull null }
            level to ExamResult(time, f[3] == "1", parts)
        }.toMap()

        /** Skips lines it can't read, so one damaged line doesn't lose the rest. Version 1 lines have no misses column. */
        fun decode(text: String): Map<String, SrsState> = text.lineSequence().mapNotNull { line ->
            val f = line.split('\t')
            if (line.startsWith("#") || line.startsWith("@") || f.size !in 3..4) return@mapNotNull null
            val level = f[1].toIntOrNull()?.takeIf { it in 1..Srs.MAX_LEVEL } ?: return@mapNotNull null
            val due = f[2].toLongOrNull() ?: return@mapNotNull null
            val misses = f.getOrNull(3)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            f[0] to SrsState(level, due, misses)
        }.toMap()

        fun decodeDays(text: String): Map<String, Day> = text.lineSequence().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size != 5 || f[0] != DAY) return@mapNotNull null
            val date = runCatching { LocalDate.parse(f[1]) }.getOrNull() ?: return@mapNotNull null
            val n = f.drop(2).map { it.toIntOrNull()?.takeIf { v -> v >= 0 } ?: return@mapNotNull null }
            date.toString() to Day(n[0], n[1], n[2])
        }.toMap()

        fun writeAtomic(file: File, text: String) {
            val tmp = File(file.parentFile, file.name + ".tmp")
            try {
                FileOutputStream(tmp).use { it.write(text.toByteArray()); it.fd.sync() }
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (e: IOException) {
                tmp.delete() // the old file stays as it was
            }
        }
    }
}
