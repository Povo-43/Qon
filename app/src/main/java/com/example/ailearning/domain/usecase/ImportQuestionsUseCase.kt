package com.example.ailearning.domain.usecase

import com.example.ailearning.data.local.text.QuestionTextParser
import com.example.ailearning.domain.model.GeneratedQuestion
import com.example.ailearning.domain.model.Question
import com.example.ailearning.domain.repository.QuestionRepository
import javax.inject.Inject

/**
 * テキスト貼り付けで問題を読み込み、学習セットに保存する。
 *
 * - 専用構文（QuestionTextParser）でテキストをパースする
 *  - 既存の contentHash と重複する問題はスキップする
 *  - 保存に成功した問題数と、スキップ数を結果として返す
 */
data class ImportQuestionsResult(
    val saved: Int,
    val skipped: Int,
    val totalParsed: Int
)

class ImportQuestionsUseCase @Inject constructor(
    private val questionRepository: QuestionRepository
) {
    operator suspend fun invoke(
        learningSetId: String,
        text: String,
        source: String = Question.SOURCE_MANUAL
    ): ImportQuestionsResult {
        val parsed = QuestionTextParser.parse(text)
        val totalParsed = parsed.size

        val savedQuestions = mutableListOf<Question>()
        var skipped = 0

        for (gq in parsed) {
            val question = QuestionTextParser.toQuestion(gq, learningSetId, source)

            // 重複チェック：同じ contentHash が既に存在すればスキップ
            val duplicate = questionRepository
                .findByContentHash(learningSetId, question.getContentHash())
                .getOrNull()
            if (duplicate != null) {
                skipped++
                continue
            }

            savedQuestions.add(question)
        }

        if (savedQuestions.isNotEmpty()) {
            questionRepository.insertAll(savedQuestions).getOrThrow()
        }

        return ImportQuestionsResult(
            saved = savedQuestions.size,
            skipped = skipped,
            totalParsed = totalParsed
        )
    }
}
