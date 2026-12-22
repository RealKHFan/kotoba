# Kotoba 言葉

Free, open-source app for learning Japanese on Android 8.0+ (made on GrapheneOS, Pixel 8 Pro).
Short lessons introduce new things; spaced-repetition reviews bring them back right before you'd forget them.

<p>
  <img src="docs/screenshots/home.png" width="200" alt="Home screen">
  <img src="docs/screenshots/words.png" width="200" alt="Word list">
  <img src="docs/screenshots/word.png" width="200" alt="A word with its kanji, examples and audio">
  <img src="docs/screenshots/typed-quiz.png" width="200" alt="Typing an answer in romaji">
</p>
<p>
  <img src="docs/screenshots/grammar.png" width="200" alt="Grammar point">
  <img src="docs/screenshots/grammar-quiz.png" width="200" alt="Grammar gap quiz, answered">
  <img src="docs/screenshots/kanji.png" width="200" alt="Kanji with stroke order">
  <img src="docs/screenshots/write.png" width="200" alt="Writing practice">
</p>
<p>
  <img src="docs/screenshots/hiragana.png" width="200" alt="Hiragana chart">
  <img src="docs/screenshots/sentence-order.png" width="200" alt="Putting a sentence in order">
  <img src="docs/screenshots/word-quiz.png" width="200" alt="Word quiz">
  <img src="docs/screenshots/settings.png" width="200" alt="Settings">
</p>
<p>
  <img src="docs/screenshots/stats.png" width="200" alt="Stats">
  <img src="docs/screenshots/listen-quiz.png" width="200" alt="Listening question">
  <img src="docs/screenshots/write-quiz.png" width="200" alt="Writing a kanji from memory">
  <img src="docs/screenshots/meaning-quiz.png" width="200" alt="A typed meaning, with I was right">
</p>
<p>
  <img src="docs/screenshots/level.png" width="200" alt="The N5 level bar, ready for the exam">
  <img src="docs/screenshots/exam.png" width="200" alt="Exam: how is the underlined word read?">
  <img src="docs/screenshots/exam-listening.png" width="200" alt="Exam: listening question">
  <img src="docs/screenshots/exam-result.png" width="200" alt="Exam result with the questions to look at again">
</p>

## What's inside

| Section | Content |
| --- | --- |
| **Words** | 4,608 words for JLPT N5 to N2 (668 N5, 376 N4, 1,785 N3, 1,779 N2), in topics (greetings, food, work, feelings, ...), with readings, romaji, their kanji and example sentences |
| **Grammar** | 345 grammar points (63 N5, 56 N4, 118 N3, 108 N2), each with a plain-English explanation, the pattern, three examples and gap-fill questions |
| **Hiragana** | The full chart: 46 basic sounds, ゛/゜ sounds and combinations like きゃ |
| **Katakana** | The same, plus sounds for foreign words like ファ and ティ |
| **Kanji** | 1,315 kanji (80 N5, 168 N4, 455 N3, 612 N2) with meanings, on and kun readings, example words and every word in the app that uses them |
| **Sentences** | 289 everyday sentences with readings, in situations like shopping, work, health and the news |
| **Exams** | For N5, N4, N3 and N2: six reading texts and fifteen listening scripts each, written for Kotoba within each level's kanji, plus questions made from the words, grammar and sentences above |

## How it works

- **Levels**: you go through JLPT N5, N4, N3 and N2 in order. The bar at the top of the home screen shows how much of your level you've learned and how much you know well (reviewed up to the one-week step at least once). Once every item of the level is known, its exam opens; passing it opens the next level's lessons and reviews. Every section can still show all levels (All, N5, N4, N3, N2) so you can look ahead.
- **Level exams**: a shorter exam with the real JLPT's parts and pass marks: vocabulary (kanji readings, spelling, words in context), grammar (the right form, the ★ word-order question), reading texts and listening (talks with a man's and a woman's voice, and quick replies). It's timed and scored like the real test, out of 180, with a minimum in every part (N5 and N4: 80 and 90 overall, 38 and 19 in the parts; N3 and N2: 95 and 90, 19 in each part). Afterwards you see your score and every question you missed, with what was said.
- **Learn**: each section has lessons of a few new items from one topic (by default 10 words, 5 kanji, one grammar point or one kana row). You read the cards, then do a short quiz.
- **Review**: everything you've learned comes back for review after 4 hours, then 8 hours, 1 day, 2 days, 4 days, a week, 2 weeks, a month and 4 months. A wrong answer moves an item back two steps and asks it again at the end of the session.
- **Questions** change each time: meaning ↔ Japanese, reading a kanji word, filling the gap in a grammar sentence, putting a sentence back in the right order, listening (hear a word, kana or sentence and say what it was) and writing a kanji or kana from memory. A missed item comes back later in the same session, asked the same way; the kind of question changes from one day's reviews to the next. Not sure? **I don't know** shows the answer instead of a guess, counts as wrong and asks again at the end.
- **Typing**: answers can be typed instead of chosen; with **Type** in the settings, every answer is typed. Type romaji (`taberu`) and it turns into kana (たべる) as you go, so no Japanese keyboard is needed; a Japanese keyboard works too. Hepburn spellings count (`shimbun`, `gen'in` or `genin`, `tsuzuku` for つづく). Meanings are typed in English: every word and kanji also takes other ways to say it (どうぞ takes "here you go", "go ahead" and "please"), British or American spelling, singular or plural, and small typos. If Kotoba marks an answer wrong that you know is right, tap **I was right**.
- **Hard items**: words and kanji you've missed three times or more are collected on the home screen for extra practice, until reviews move them up to Known.
- **Stats**: your streak, the reviews coming up this week, the last two weeks of activity, how far you are in each section and the hard items.
- **Stroke order**: every kana and kanji page shows the character being written stroke by stroke. **Practice** lets you write it with your finger, tracing or from memory; each stroke is checked for shape, position and direction.
- **Audio**: every kana, word, kanji example, sentence and grammar example can be played, with natural pitch accent (箸 and 橋 sound different). The clips are in the app, so this works offline.
- **Backup**: on first start Kotoba asks for a folder and then saves your progress, passed exams and settings there as `kotoba-progress.txt` after every lesson, review and settings change, so you can back it up however you like (Syncthing, a computer, a USB stick). Pick the same folder after a reinstall or on a new phone and Kotoba offers to restore it. No storage permission is needed: you choose the folder in Android's own file picker.
- **Settings**: theme, lesson sizes, choose/type/mix answers, listening and writing questions, writing help (off: no hints, and missing one stroke four times in a row counts as wrong), romaji on or off, readings above kanji in quizzes, reviews per session, sound on or off, the backup folder, and resetting progress.
- Kanji are always drawn with Japanese glyphs, even on a phone set to English or German.

## Privacy

- No internet permission, no permissions at all, no Google code, no ads, no tracking.
- Your progress is one small file on your phone, copied to the backup folder you chose (if you chose one). Android backup (Seedvault on GrapheneOS) can include it too.

## Install

1. Download `Kotoba-<version>.apk` from [Releases](https://github.com/RealKHFan/kotoba/releases).
2. Open it on your phone and allow installing from your browser or file manager.

Check that the APK is the real one: its signing certificate SHA-256 is

```
47:63:0C:6E:6F:32:DF:26:90:DC:D2:B9:BD:FB:A4:51:2F:E0:7E:09:C4:5E:48:E8:7D:0A:AE:10:3B:55:16:8B
```

(`apksigner verify --print-certs Kotoba-<version>.apk`, or the AppVerifier app.)

## Build

Kotlin + Jetpack Compose, no other libraries.

```
./gradlew testDebugUnitTest      # logic tests, plus a check that every content file parses
./gradlew recordRoborazziDebug   # screenshots of the main screens in app/src/test/screenshots
./gradlew assembleRelease        # set KOTOBA_KEYSTORE, KOTOBA_KEYSTORE_PASSWORD, KOTOBA_KEY_ALIAS to sign
```

The learning content is plain text in `app/src/main/assets` (one line per word, kanji or sentence; one block per grammar point), so fixes and additions are easy to make.
After changing it, rebuild the generated files:

```
python3 tools/strokes.py /path/to/kanjivg     # stroke order, from a KanjiVG checkout
python3 tools/audio.py --only-missing         # sound clips for new or changed text (needs style-bert-vits2 and ffmpeg)
python3 tools/audio.py --only-missing --recheck  # also remake clips a speech recognizer can't make out (needs faster-whisper)
```

## Credits

The words, sentences, grammar notes and quizzes were written for Kotoba. Readings were checked against
[JMdict and KANJIDIC2](https://www.edrdg.org/) and the [MeCab](https://taku910.github.io/mecab/) tokenizer with UniDic; none of that data ships in the app.

- Stroke order: [KanjiVG](https://kanjivg.tagaini.net) by Ulrich Apel and contributors, [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/). Converted to point lists for Kotoba (`app/src/main/assets/strokes.txt`, same license).
- Voice: words and sentences made with [Style-Bert-VITS2](https://github.com/litagin02/Style-Bert-VITS2) and the [JVNV M2 voice model](https://huggingface.co/litagin/style_bert_vits2_jvnv) (trained on the JVNV corpus), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); single kana made with [Open JTalk](https://open-jtalk.sourceforge.net/) and its HTS voice (Modified BSD). The clips in `app/src/main/assets/audio` are under CC BY-SA 4.0.
- Icon: the character 言 from Noto Serif CJK JP (SIL Open Font License).

## License

[GPL-3.0](LICENSE)
