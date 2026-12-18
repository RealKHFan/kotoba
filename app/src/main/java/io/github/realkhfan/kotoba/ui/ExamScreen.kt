package io.github.realkhfan.kotoba.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.realkhfan.kotoba.data.Exam
import io.github.realkhfan.kotoba.data.ExamQuestion
import io.github.realkhfan.kotoba.data.ExamResult
import io.github.realkhfan.kotoba.data.ExamSpec
import io.github.realkhfan.kotoba.data.JLPT_LEVELS
import io.github.realkhfan.kotoba.data.Library
import io.github.realkhfan.kotoba.data.Part
import io.github.realkhfan.kotoba.data.Progress
import kotlinx.coroutines.delay
import kotlin.random.Random

private const val PLAYS = 2

/**
 * A level exam in three steps: what it holds, the questions (no feedback until the end, a clock running), and
 * the score. The seed, answers and start time are saved, so the same exam comes back after the app was killed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamScreen(
    level: Int, library: Library, progress: Progress, close: () -> Unit,
    clock: () -> Long = System::currentTimeMillis, firstSeed: Long = Random.nextLong(),
) {
    val spec = remember(level) { ExamSpec.of(level) }
    val seed by rememberSaveable { mutableLongStateOf(firstSeed) }
    val questions = remember(seed) { Exam.make(library, level, Random(seed)) }
    var startedAt by rememberSaveable { mutableLongStateOf(0L) }
    var index by rememberSaveable { mutableStateOf(0) }
    var answers by rememberSaveable { mutableStateOf(IntArray(questions.size) { -1 }) }
    var plays by rememberSaveable { mutableStateOf(IntArray(questions.size)) }
    var result by rememberSaveable { mutableStateOf<IntArray?>(null) }
    var passed by rememberSaveable { mutableStateOf(false) }
    var resultTime by rememberSaveable { mutableLongStateOf(0L) }
    var leaving by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(clock()) }
    val running = startedAt > 0 && result == null
    val left = spec.minutes * 60_000L - (now - startedAt)

    fun finish() {
        // The clock can run out while a dialog is open; the exam is scored once and the dialogs go away.
        leaving = false
        finishing = false
        if (result != null) return
        val r = Exam.score(spec, questions, answers.map { it.takeIf { a -> a >= 0 } }, clock())
        progress.recordExam(level, r)
        result = r.parts.toIntArray()
        passed = r.passed
        resultTime = r.time
    }
    LaunchedEffect(running) {
        while (running) {
            now = clock()
            if (spec.minutes * 60_000L - (now - startedAt) <= 0) { finish(); break }
            delay(1000)
        }
    }
    BackHandler(enabled = running) { leaving = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (running) "N$level exam · ${clockText(left)} left" else "N$level exam",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = { IconButton(onClick = { if (running) leaving = true else close() }) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                result != null -> ExamResultView(spec, questions, answers, ExamResult(resultTime, passed, result!!.toList()), close)
                !running -> ExamIntro(spec, questions) { startedAt = clock(); now = startedAt }
                else -> {
                    LinearProgressIndicator(progress = { (index + 1f) / questions.size }, modifier = Modifier.fillMaxWidth())
                    ExamQuestionView(
                        questions[index], index, questions.size, answers[index], plays[index],
                        onPick = { answers = answers.copyOf().also { a -> a[index] = it } },
                        onPlayed = { plays = plays.copyOf().also { p -> p[index]++ } },
                        modifier = Modifier.weight(1f),
                    )
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { index-- }, enabled = index > 0, modifier = Modifier.weight(1f)) { Text("Back") }
                        if (index < questions.lastIndex) {
                            Button(onClick = { index++ }, modifier = Modifier.weight(1f)) { Text("Next") }
                        } else {
                            Button(onClick = { if (answers.any { it < 0 }) finishing = true else finish() }, modifier = Modifier.weight(1f)) { Text("Finish") }
                        }
                    }
                }
            }
        }
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text("Leave the exam?") },
            text = { Text("This try won't count, and the next one has other questions.") },
            confirmButton = { TextButton(onClick = { leaving = false; close() }) { Text("Leave") } },
            dismissButton = { TextButton(onClick = { leaving = false }) { Text("Keep going") } },
        )
    }
    if (finishing) {
        val open = answers.count { it < 0 }
        AlertDialog(
            onDismissRequest = { finishing = false },
            title = { Text("Finish the exam?") },
            text = { Text(if (open == 1) "1 question has no answer yet. It counts as wrong." else "$open questions have no answer yet. They count as wrong.") },
            confirmButton = { TextButton(onClick = { finishing = false; finish() }) { Text("Finish") } },
            dismissButton = { TextButton(onClick = { finishing = false }) { Text("Go back") } },
        )
    }
}

private fun clockText(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun ExamIntro(spec: ExamSpec, questions: List<ExamQuestion>, start: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("JLPT N${spec.level} practice exam", style = MaterialTheme.typography.headlineSmall)
        Text(
            "The same parts and pass marks as the real test, with fewer questions: ${questions.size} questions in ${spec.minutes} minutes.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Part.entries.forEach { part ->
                    val n = questions.count { it.part == part }
                    if (n > 0) Text("${part.japanese}  ${part.title}: $n questions", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Text("How it's scored", style = MaterialTheme.typography.titleMedium)
        Text(
            spec.scored.joinToString("\n") { "${it.title}: 0 to ${it.max}, at least ${it.min}" } +
                "\nTotal: 0 to 180, at least ${spec.pass} to pass. Below the minimum in any part fails the exam, as in the real test.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "No answers are shown until the end. Each recording plays when its question opens, and you can play it once more. " +
                "Where two answers could otherwise both fit, the English meaning is shown under the question.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = start, modifier = Modifier.padding(top = 8.dp)) { Text("Start the exam") }
    }
}

/** Japanese text with the part between ⟦ and ⟧ underlined. */
fun underlined(text: String): AnnotatedString = buildAnnotatedString {
    val start = text.indexOf('⟦')
    val end = text.indexOf('⟧')
    if (start < 0 || end < start) { append(text); return@buildAnnotatedString }
    append(text.substring(0, start))
    withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(text.substring(start + 1, end)) }
    append(text.substring(end + 1))
}

@Composable
private fun ExamQuestionView(
    q: ExamQuestion, index: Int, count: Int, picked: Int, played: Int,
    onPick: (Int) -> Unit, onPlayed: () -> Unit, modifier: Modifier,
) {
    val speaker = LocalSpeaker.current
    LaunchedEffect(index) {
        if (q.clip != null && played == 0) { speaker.play(q.clip); onPlayed() }
    }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(
            "${q.part.japanese}  ${q.part.title.uppercase()} · ${index + 1} of $count",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        )
        Text(q.prompt, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        q.passage?.let {
            Card(Modifier.fillMaxWidth().padding(top = 12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
            }
        }
        if (q.clip != null) {
            FilledTonalButton(
                onClick = { speaker.play(q.clip); onPlayed() }, enabled = played < PLAYS, modifier = Modifier.padding(top = 16.dp),
            ) {
                Icon(SpeakerIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (played < PLAYS) "Play again (${PLAYS - played} left)" else "Played twice")
            }
        }
        if (q.text.isNotEmpty()) Text(underlined(q.text), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp))
        q.hint?.let {
            Text("Meaning: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
        Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            q.options.forEachIndexed { i, option -> ExamOption("${i + 1}  $option", picked == i) { onPick(i) } }
        }
    }
}

@Composable
private fun ExamOption(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.secondaryContainer else colors.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun ExamResultView(spec: ExamSpec, questions: List<ExamQuestion>, answers: IntArray, result: ExamResult, close: () -> Unit) {
    val missed = questions.indices.filter { answers[it] != questions[it].answer }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (result.passed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(if (result.passed) "Passed" else "Not passed yet", style = MaterialTheme.typography.headlineMedium)
                Text("${result.total} of 180 · pass mark ${spec.pass}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                Text(
                    when {
                        !result.passed -> "Keep reviewing and try again when you're ready. The next try has other questions."
                        spec.level == JLPT_LEVELS.last() -> "That was the last level: every exam Kotoba has is passed."
                        else -> "N${spec.level - 1} lessons and reviews are open now."
                    },
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        spec.scored.forEachIndexed { i, s ->
            val ok = result.parts[i] >= s.min
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = MaterialTheme.typography.titleMedium)
                    Text("at least ${s.min} needed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${result.parts[i]} / ${s.max}", style = MaterialTheme.typography.titleLarge, color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
            }
        }
        Button(onClick = close, modifier = Modifier.padding(vertical = 8.dp)) { Text("Done") }
        if (missed.isNotEmpty()) {
            HorizontalDivider()
            Text(if (missed.size == 1) "1 question to look at again" else "${missed.size} questions to look at again", style = MaterialTheme.typography.titleMedium)
            missed.forEach { i ->
                val q = questions[i]
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text("${i + 1}. ${q.part.title} · ${q.prompt}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    if (q.text.isNotEmpty()) Text(underlined(q.text), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                    q.transcript?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
                    Text(
                        "Right: ${q.options[q.answer]}" + if (answers[i] >= 0) "   ·   yours: ${q.options[answers[i]]}" else "   ·   no answer",
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
