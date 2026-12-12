package com.example.ailearning.data.local.text

import com.example.ailearning.domain.model.DuplicateCheck
import com.example.ailearning.domain.model.GeneratedQuestion
import com.example.ailearning.domain.model.Question

/**
 * テキスト貼り付け用の専用構文をパースして [GeneratedQuestion] のリストに変換する。
 *
 * 【AI フレンドリー構文（推奨）】
 *
 *   Q: 問題文
 *   O: 選択肢A, 選択肢B, 選択肢C, 選択肢D
 *   A: 正解（選択肢の文章、または 1-4 / A-D）
 *   E: 解説（任意）
 *
 * 問題間の区切りは `---` または空行 2 連続。
 *
 * 【従来構文（互換）】
 *
 *   Q. 問題文
 *   1. 選択肢A
 *   2. 選択肢B
 *   3. 選択肢C
 *   4. 選択肢D
 *   答え: 1          （または 答え: A / 答え: 東京 など）
 *   解説: 解説文      （任意）
 *
 * 正解は番号（1-4）、文字（A-D）、または選択肢の文章そのもので指定可能。
 */
object QuestionTextParser {

    // ---------- AI フレンドリー構文用プレフィックス ----------
    private val aiQuestionPrefix = "Q:"
    private val aiOptionPrefix = "O:"
    private val aiAnswerPrefix = "A:"
    private val aiExplanationPrefix = "E:"

    // ---------- 従来構文用プレフィックス ----------
    private val questionPrefixes = listOf("Q.", "Q：", "Q:", "問題", "question")
    private val optionPrefixes = listOf("1.", "2.", "3.", "4.", "①", "②", "③", "④",
        "A.", "B.", "C.", "D.", "a.", "b.", "c.", "d.")
    private val answerKeys = listOf("答え", "正解", "answer", "correct", "ans")
    private val explanationKeys = listOf("解説", "explanation", "explain", "commentary")

    /** 貼り付けテキストをパースする。失敗した問題はスキップし、成功したものだけ返す。 */
    fun parse(text: String): List<GeneratedQuestion> {
        if (text.isBlank()) return emptyList()

        val blocks = splitIntoBlocks(text)
        return blocks.mapNotNull { parseBlock(it) }
    }

    /** テキストを 1 問ずつのブロックに分割する。 */
    private fun splitIntoBlocks(text: String): List<String> {
        val lines = text.lines()
        val blocks = mutableListOf<String>()
        val current = mutableListOf<String>()

        fun flush() {
            val block = current.joinToString("\n").trim()
            if (block.isNotBlank()) blocks.add(block)
            current.clear()
        }

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed == "---") {
                flush()
            } else {
                current.add(trimmed)
            }
        }
        flush()
        return blocks
    }

    private fun parseBlock(block: String): GeneratedQuestion? {
        val lines = block.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return null

        // AI フレンドリー構文か判定（Q: / O: / A: / E: のいずれかが含まれている）
        val hasAiSyntax = lines.any { line ->
            line.startsWith(aiQuestionPrefix, ignoreCase = true) ||
                line.startsWith(aiOptionPrefix, ignoreCase = true) ||
                line.startsWith(aiAnswerPrefix, ignoreCase = true) ||
                line.startsWith(aiExplanationPrefix, ignoreCase = true)
        }

        return if (hasAiSyntax) parseAiSyntaxBlock(lines) else parseLegacyBlock(lines)
    }

    /** AI フレンドリー構文（Q:/O:/A:/E:）をパースする。 */
    private fun parseAiSyntaxBlock(lines: List<String>): GeneratedQuestion? {
        var questionText = ""
        val optionBuffer = mutableListOf<String>()
        var answerRaw = ""
        var explanationRaw = ""

        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith(aiQuestionPrefix, ignoreCase = true) -> {
                    questionText = stripPrefix(trimmed, listOf(aiQuestionPrefix)).trim()
                }
                trimmed.startsWith(aiOptionPrefix, ignoreCase = true) -> {
                    val optionsPart = stripPrefix(trimmed, listOf(aiOptionPrefix)).trim()
                    // カンマ区切りで複数選択肢を一度に受け取る
                    optionBuffer.addAll(optionsPart.split(",").map { it.trim() }.filter { it.isNotBlank() })
                }
                trimmed.startsWith(aiAnswerPrefix, ignoreCase = true) -> {
                    answerRaw = stripPrefix(trimmed, listOf(aiAnswerPrefix)).trim()
                }
                trimmed.startsWith(aiExplanationPrefix, ignoreCase = true) -> {
                    explanationRaw = stripPrefix(trimmed, listOf(aiExplanationPrefix)).trim()
                }
            }
        }

        if (questionText.isBlank()) return null
        val options = optionBuffer.filter { it.isNotBlank() }.take(4)
        if (options.size < 2) return null

        val correctIndex = resolveCorrectIndex(answerRaw, options)
        return GeneratedQuestion(
            questionText = questionText,
            options = options,
            correctAnswer = correctIndex,
            explanation = explanationRaw.trim(),
            difficulty = 3,
            category = ""
        )
    }

    /** 従来構文（Q. / 1. / 答え: / 解説:）をパースする。 */
    private fun parseLegacyBlock(lines: List<String>): GeneratedQuestion? {
        // 1 行目または Q. プレフィックス行を問題文として扱う
        val questionLine = lines.firstOrNull { isQuestionLine(it) } ?: lines.first()
        val questionText = stripPrefix(questionLine, questionPrefixes).trim()
        if (questionText.isBlank()) return null

        val optionLines = mutableListOf<String>()
        var answerLine = ""
        var explanationLine = ""

        for (line in lines.drop(1)) {
            val trimmed = line.trim()
            when {
                isOptionLine(trimmed) -> optionLines.add(stripPrefix(trimmed, optionPrefixes).trim())
                isAnswerLine(trimmed) -> answerLine = extractValue(trimmed, answerKeys)
                isExplanationLine(trimmed) -> explanationLine = extractValue(trimmed, explanationKeys)
                else -> {
                    if (optionLines.isNotEmpty() && answerLine.isBlank() && explanationLine.isBlank()) {
                        optionLines[optionLines.size - 1] += " $trimmed"
                    }
                }
            }
        }

        val options = optionLines.filter { it.isNotBlank() }.take(4)
        if (options.size < 2) return null

        val correctIndex = resolveCorrectIndex(answerLine, options)
        return GeneratedQuestion(
            questionText = questionText,
            options = options,
            correctAnswer = correctIndex,
            explanation = explanationLine.trim(),
            difficulty = 3,
            category = ""
        )
    }

    private fun isQuestionLine(line: String): Boolean =
        questionPrefixes.any { line.startsWith(it, ignoreCase = true) }

    private fun isOptionLine(line: String): Boolean =
        optionPrefixes.any { line.startsWith(it, ignoreCase = true) }

    private fun isAnswerLine(line: String): Boolean =
        answerKeys.any { key -> line.startsWith(key, ignoreCase = true) && line.length > key.length && line[key.length] in listOf(':', '：', ' ', '\t') }

    private fun isExplanationLine(line: String): Boolean =
        explanationKeys.any { key -> line.startsWith(key, ignoreCase = true) && line.length > key.length && line[key.length] in listOf(':', '：', ' ', '\t') }

    private fun stripPrefix(line: String, prefixes: List<String>): String =
        prefixes.firstOrNull { line.startsWith(it, ignoreCase = true) }
            ?.let { line.substring(it.length) }
            ?: line

    private fun stripPrefix(line: String, prefix: String): String =
        if (line.startsWith(prefix, ignoreCase = true)) line.substring(prefix.length) else line

    private fun extractValue(line: String, keys: List<String>): String {
        val key = keys.firstOrNull { line.startsWith(it, ignoreCase = true) } ?: return ""
        val after = line.substring(key.length).trim()
        return after.removePrefix(":").removePrefix("：").trim()
    }

    /** 正解の 0 始まりインデックスを返す。判定不能なら 0。 */
    private fun resolveCorrectIndex(answerRaw: String, options: List<String>): Int {
        val text = answerRaw.trim()
        if (text.isBlank()) return 0

        // 選択肢の文章そのもので指定された場合
        val exactMatch = options.indexOfFirst { it.trim().equals(text, ignoreCase = true) }
        if (exactMatch >= 0) return exactMatch

        // 文字 A-D
        val letter = text.firstOrNull { it in 'A'..'D' || it in 'a'..'d' }
        if (letter != null) {
            val index = letter.uppercaseChar().code - 'A'.code
            return index.coerceIn(0, options.size - 1)
        }

        // 数字 1-4（または 0-3）
        val digits = text.filter { it.isDigit() }.toIntOrNull() ?: return 0
        return when {
            digits in 1..options.size -> digits - 1
            digits in 0 until options.size -> digits
            else -> 0
        }
    }

    /** GeneratedQuestion を Question エンティティに変換する。 */
    fun toQuestion(gq: GeneratedQuestion, learningSetId: String, source: String = Question.SOURCE_MANUAL): Question {
        val padded = buildList {
            addAll(gq.options.take(4))
            while (size < 4) add("―")
        }
        return Question(
            learningSetId = learningSetId,
            questionText = gq.questionText,
            optionA = padded[0],
            optionB = padded[1],
            optionC = padded[2],
            optionD = padded[3],
            correctAnswer = gq.correctAnswer.coerceIn(0, 3),
            explanation = gq.explanation,
            difficulty = gq.difficulty.coerceIn(Question.DIFFICULTY_MIN, Question.DIFFICULTY_MAX),
            category = gq.category.takeIf { it.isNotBlank() } ?: "manual",
            source = source,
            aiModelUsed = null,
            duplicateCheck = DuplicateCheck(
                contentHash = gq.questionText.hashCode().toString(),
                optionsHash = padded.joinToString("|").hashCode().toString()
            )
        )
    }
}
