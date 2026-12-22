package io.github.realkhfan.kotoba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.realkhfan.kotoba.data.ExamSpec
import io.github.realkhfan.kotoba.data.JLPT_LEVELS
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.realkhfan.kotoba.data.Library
import io.github.realkhfan.kotoba.data.Progress
import io.github.realkhfan.kotoba.data.Section
import io.github.realkhfan.kotoba.data.Stats

fun waitText(ms: Long): String {
    val minutes = (ms + 59_999) / 60_000
    return when {
        minutes < 60 -> "$minutes min"
        minutes < 48 * 60 -> "${(minutes + 59) / 60} h"
        else -> "${(minutes + 1439) / 1440} days"
    }
}

@Composable
fun HomeScreen(library: Library, progress: Progress, now: Long, backupFailing: Boolean = false, open: (String) -> Unit) {
    // One pass over every item for all the counts on this screen.
    val overview = progress.overview(library, now)
    val all = overview.all
    Scaffold { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding() + 24.dp, bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text("Kotoba", style = MaterialTheme.typography.headlineLarge)
                        Text("言葉 · a little Japanese every day", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { open("stats") }) { Icon(StatsIcon, contentDescription = "Stats") }
                    IconButton(onClick = { open("settings") }) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                }
            }
            item { LevelCard(library, progress, open) }
            if (backupFailing) item {
                Card(
                    onClick = { open("settings") }, modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        "Backup failed: Kotoba can't reach its backup folder. Tap to choose it again.",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp),
                    )
                }
            }
            item { ReviewCard(all, overview.nextDue?.let { it - now }) { open("review:all") } }
            val hard = overview.hard
            if (hard > 0) item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text(if (hard == 1) "1 hard item" else "$hard hard items", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Missed three times or more. Practise them as often as you like; it doesn't change their reviews.",
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp),
                        )
                        OutlinedButton(onClick = { open("practice:hard") }, modifier = Modifier.padding(top = 12.dp)) { Text("Practise") }
                    }
                }
            }
            item {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionCard(Section.HIRAGANA, overview.sections.getValue(Section.HIRAGANA), Modifier.weight(1f).fillMaxHeight(), open)
                    SectionCard(Section.KATAKANA, overview.sections.getValue(Section.KATAKANA), Modifier.weight(1f).fillMaxHeight(), open)
                }
            }
            item { SectionCard(Section.WORDS, overview.sections.getValue(Section.WORDS), Modifier.fillMaxWidth(), open, "Everyday words for JLPT N5 to N2") }
            item { SectionCard(Section.GRAMMAR, overview.sections.getValue(Section.GRAMMAR), Modifier.fillMaxWidth(), open, "Patterns explained, with examples and gap quizzes") }
            item {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionCard(Section.KANJI, overview.sections.getValue(Section.KANJI), Modifier.weight(1f).fillMaxHeight(), open)
                    SectionCard(Section.SENTENCES, overview.sections.getValue(Section.SENTENCES), Modifier.weight(1f).fillMaxHeight(), open)
                }
            }
        }
    }
}

private val levelNames = mapOf(5 to "Beginner", 4 to "Elementary", 3 to "Intermediate", 2 to "Upper intermediate")

/**
 * Where the learner is on the way from N5 to N2: the current level's items learned and known (reached the
 * one-week step), and its exam once every item is known. Passing the exam opens the next level.
 */
@Composable
fun LevelCard(library: Library, progress: Progress, open: (String) -> Unit) {
    val level = progress.unlocked
    val lastLevel = JLPT_LEVELS.last()
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                JLPT_LEVELS.forEach { l -> LevelStep(l, passed = l > level, current = l == level) }
            }
            if (progress.allPassed) {
                Text("N$lastLevel passed · every level done", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                Text(
                    "You passed every exam Kotoba has, N${JLPT_LEVELS.first()} to N$lastLevel. Keep up your reviews so it all stays fresh.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp),
                )
                return@Column
            }
            val status = progress.levelStatus(library.all, level)
            val spec = ExamSpec.of(level)
            if (status.total == 0) {
                Text("N${level + 1} passed", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                Text(
                    "Everything Kotoba has so far is open. N$level words, kanji and grammar come in a later version.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp),
                )
                return@Column
            }
            Text("N$level · ${levelNames[level]}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
            Text(
                "%,d of %,d known for a week · %,d learned".format(status.known, status.total, status.learned),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            )
            LevelBar(status.learned.toFloat() / status.total, status.known.toFloat() / status.total, "${status.known} of ${status.total} known, ${status.learned} learned")
            val last = progress.exam(level)
            if (status.ready) {
                Text(
                    "Every N$level item is known. Take the exam: about ${spec.minutes} minutes, ${spec.questions} questions, pass mark ${spec.pass} of 180.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp),
                )
                Button(onClick = { open("exam:$level") }, modifier = Modifier.padding(top = 12.dp)) { Text("Take the N$level exam") }
            } else {
                Text(
                    "Learn every N$level item and review it up to the one-week step. Then the N$level exam opens; " +
                        if (level == lastLevel) "it's the last one." else "passing it opens N${level - 1}.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp),
                )
            }
            if (last != null && !last.passed) {
                Text(
                    "Last try: ${last.total} of 180 (${spec.scored.zip(last.parts).joinToString(", ") { (s, p) -> "${s.title.lowercase()} $p" }}).",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun LevelStep(level: Int, passed: Boolean, current: Boolean) {
    val color = when {
        passed -> MaterialTheme.colorScheme.primary
        current -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
    }
    val text = if (passed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics { contentDescription = "N$level " + if (passed) "passed" else if (current) "current level" else "locked" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (passed) Icon(Icons.Filled.Check, contentDescription = null, tint = text, modifier = Modifier.size(14.dp).padding(end = 2.dp))
        Text("N$level", style = MaterialTheme.typography.labelLarge, color = if (current || passed) text else text.copy(alpha = 0.6f))
    }
}

/** Two bars in one: learned (light) and known for a week (strong). */
@Composable
private fun LevelBar(learned: Float, known: Float, description: String) {
    Box(
        Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface)
            .semantics { contentDescription = description },
    ) {
        Box(Modifier.fillMaxWidth(learned.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
        Box(Modifier.fillMaxWidth(known.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
private fun ReviewCard(stats: Stats, nextIn: Long?, onReview: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            when {
                stats.due > 0 -> {
                    Text(if (stats.due == 1) "1 review waiting" else "%,d reviews waiting".format(stats.due), style = MaterialTheme.typography.titleLarge)
                    Text("Each right answer moves an item up a level.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                    Button(onClick = onReview, modifier = Modifier.padding(top = 16.dp)) { Text("Start reviews") }
                }
                nextIn != null -> {
                    Text("All caught up", style = MaterialTheme.typography.titleLarge)
                    Text("Next review in ${waitText(nextIn)}. Time for a new lesson?", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                }
                else -> {
                    Text("Start with a lesson", style = MaterialTheme.typography.titleLarge)
                    Text("Pick a section below. What you learn comes back here for review.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    section: Section,
    stats: Stats,
    modifier: Modifier,
    open: (String) -> Unit,
    description: String? = null,
) {
    val container = when (section) {
        Section.WORDS -> MaterialTheme.colorScheme.primaryContainer
        Section.GRAMMAR -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Card(onClick = { open("section:${section.name}") }, modifier = modifier, colors = CardDefaults.cardColors(containerColor = container)) {
        Column(Modifier.padding(16.dp)) {
            Text(section.japanese, style = if (description != null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge)
            Text(section.title, style = MaterialTheme.typography.titleMedium)
            description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
            Text(
                "%,d / %,d learned".format(stats.learned, stats.total) + if (stats.due > 0) " · ${stats.due} due" else "",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
            )
            LinearProgressIndicator(
                progress = { if (stats.total == 0) 0f else stats.learned.toFloat() / stats.total },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
