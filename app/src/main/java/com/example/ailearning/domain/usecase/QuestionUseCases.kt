package com.example.ailearning.domain.usecase

import com.example.ailearning.data.local.file.MaterialImageStore
import com.example.ailearning.data.log.GenerationLog
import com.example.ailearning.domain.model.CategoryTrend
import com.example.ailearning.domain.model.Question
import com.example.ailearning.domain.model.QuestionTrendSummary
import com.example.ailearning.domain.model.QuestionWithStats
import com.example.ailearning.domain.repository.AiRepository
import com.example.ailearning.domain.repository.LearningSetRepository
import com.example.ailearning.domain.repository.QuestionRepository
import com.example.ailearning.domain.model.GenerateQuestionsRequest
import javax.inject.Inject

class GenerateQuestionsUseCase @Inject constructor(
    private val aiRepository: AiRepository,
    private val questionRepository: QuestionRepository,
    private val learningSetRepository: LearningSetRepository,
    private val materialImageStore: MaterialImageStore
) {
    operator suspend fun invoke(learningSetId: String, count: Int = 10, maxTokens: Int? = null): Result<List<Question>> {
        return invoke(learningSetId, count, emptyList(), maxTokens)
    }

    operator suspend fun invoke(learningSetId: String, count: Int, excludeIds: List<String>, maxTokens: Int? = null): Result<List<Question>> {
        return try {
            val learningSetResult = learningSetRepository.getByIdOnce(learningSetId)
            if (learningSetResult.isFailure) return Result.failure(learningSetResult.exceptionOrNull() ?: Exception("Learning set not found"))

            val learningSet = learningSetResult.getOrNull() ?: return Result.failure(Exception("Learning set not found"))
            GenerationLog.log("リクエストを組み立て中… (${learningSet.name})")

            val existingQuestions = questionRepository.getRecentQuestions(learningSetId, 50).getOrElse { emptyList() }
            val recentExcludeIds = existingQuestions.map { it.id }
            val allExcludeIds = (recentExcludeIds + excludeIds).distinct()
            val previousQuestions = existingQuestions.take(20).map { q ->
                com.example.ailearning.domain.model.QuestionSummary(q.questionText, q.category, q.difficulty)
            }

            // 出題元教材（テキスト + 画像）
            val materialImages = materialImageStore.loadMaterialImages(learningSet.materialImages)

            // 既出問題の傾向（分野別出題数・難易度分布・分野別正答率）
            val trendSummary = buildTrendSummary(
                questionRepository.getQuestionsWithStats(learningSetId, TREND_FETCH_LIMIT).getOrElse { emptyList() }
            )

            val request = GenerateQuestionsRequest(
                learningSet = learningSet,
                count = count,
                excludeQuestionIds = allExcludeIds,
                previousQuestions = previousQuestions,
                materialText = learningSet.materialText,
                materialImages = materialImages,
                trendSummary = trendSummary,
                maxTokens = maxTokens
            )
            
            val response = aiRepository.generateQuestions(request).getOrThrow()

            val generated = response.questions
            GenerationLog.log("AI応答を解析: ${generated.size}問を受け取りました (${response.modelUsed})")
            if (generated.isEmpty()) {
                return Result.failure(
                    Exception(
                        "AIから問題を取得できませんでした（応答の解析に失敗）。\n" +
                            "モデルを変更するか、もう一度お試しください。"
                    )
                )
            }

            val filteredQuestions = generated
                .map { it.toQuestion(learningSetId, response.modelUsed) }
                // AIが1回の応答内で同じ問題文を複数返すことがある。
                // DB重複チェックは既存分しか見ないため、ここで同一バッチ内も畳んでおく
                .distinctBy { it.getContentHash().ifBlank { it.id } }
                .filter { q ->
                    questionRepository.findByContentHash(learningSetId, q.getContentHash()).getOrNull() == null
                }

            if (filteredQuestions.isEmpty()) {
                return Result.failure(
                    Exception(
                        "生成された${generated.size}問はすべて既存の問題と重複していました。\n" +
                            "もう一度生成するか、学習範囲を変えてみてください。"
                    )
                )
            }

            GenerationLog.log("重複除外: ${generated.size}問 → 新規${filteredQuestions.size}問。保存中…")
            questionRepository.insertAll(filteredQuestions).getOrThrow()

            Result.success(filteredQuestions)
        } catch (e: Exception) {
            GenerationLog.log("✖ 問題生成エラー: ${GenerationLog.short(e.message)}")
            Result.failure(e)
        }
    }

    /**
     * 保有する問題から「知識の傾向」サマリーを作る。
     * - 分野別: 出題数と回答統計（正答率＝学習者の弱点把握に使う）
     * - 難易度: 分布（偏りを避けた出題指示に使う）
     */
    private fun buildTrendSummary(stats: List<QuestionWithStats>): QuestionTrendSummary? {
        if (stats.isEmpty()) return null
        val categoryTrends = stats
            .groupBy { it.question.category }
            .map { (category, list) ->
                CategoryTrend(
                    category = category,
                    questionCount = list.size,
                    attempts = list.sumOf { it.attempts },
                    correct = list.sumOf { it.correct }
                )
            }
            .sortedWith(compareByDescending<CategoryTrend> { it.questionCount }.thenBy { it.category })
        val difficultyCounts = stats.groupingBy { it.question.difficulty }.eachCount()
        return QuestionTrendSummary(
            totalQuestions = stats.size,
            categoryTrends = categoryTrends,
            difficultyCounts = difficultyCounts
        )
    }

    companion object {
        /** 傾向集計のために引く最大件数 */
        const val TREND_FETCH_LIMIT = 500
    }
}

/**
 * ランダム出題。単純なランダムではなく、回答統計に基づく重み付き選択を行う。
 *
 * - 未回答の問題を最優先で出す
 * - 誤答の多い問題はそれなりに出る（復習価値があるため）
 * - 毎回正解している問題はほとんど出ない
 *
 * @param excludeIds 除外する問題ID（セッション内で回答済みなど）。統計による重み付けは別途効くため、
 *                    過去すべての回答済み問題を渡す必要はない。
 */
class GetRandomQuestionsUseCase @Inject constructor(
    private val repository: QuestionRepository
) {
    operator suspend fun invoke(learningSetId: String, limit: Int): Result<List<Question>> {
        return invoke(learningSetId, limit, emptyList())
    }

    operator suspend fun invoke(learningSetId: String, limit: Int, excludeIds: List<String>): Result<List<Question>> {
        return try {
            val candidates = repository.getQuestionsWithStats(learningSetId, FETCH_LIMIT)
                .getOrElse { emptyList() }
            Result.success(QuestionSelectionPolicy.select(candidates, limit, excludeIds.toSet()))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        /** 候補として引く最大件数（ローカルDBなので十分な数を確保する） */
        const val FETCH_LIMIT = 1000
    }
}

class GetQuestionsByCategoryUseCase @Inject constructor(
    private val repository: QuestionRepository
) {
    operator suspend fun invoke(learningSetId: String, category: String, limit: Int): Result<List<Question>> {
        return repository.getQuestionsByCategory(learningSetId, category, limit).distinctByContentHash()
    }
    
    operator suspend fun invoke(learningSetId: String, category: String, limit: Int, excludeIds: List<String>): Result<List<Question>> {
        return repository.getQuestionsByCategory(learningSetId, category, limit, excludeIds).distinctByContentHash()
    }
}

class GetQuestionsByDifficultyUseCase @Inject constructor(
    private val repository: QuestionRepository
) {
    operator suspend fun invoke(learningSetId: String, difficulty: Int, limit: Int): Result<List<Question>> {
        return repository.getQuestionsByDifficulty(learningSetId, difficulty, limit).distinctByContentHash()
    }
    
    operator suspend fun invoke(learningSetId: String, difficulty: Int, limit: Int, excludeIds: List<String>): Result<List<Question>> {
        return repository.getQuestionsByDifficulty(learningSetId, difficulty, limit, excludeIds).distinctByContentHash()
    }
}

class GetWeakQuestionsUseCase @Inject constructor(
    private val repository: QuestionRepository
) {
    operator suspend fun invoke(learningSetId: String, limit: Int): Result<List<Question>> {
        return repository.getWeakQuestions(learningSetId, limit).distinctByContentHash()
    }
    
    operator suspend fun invoke(learningSetId: String, limit: Int, excludeIds: List<String>): Result<List<Question>> {
        return repository.getWeakQuestions(learningSetId, limit, excludeIds).distinctByContentHash()
    }
}

/**
 * 同じ問題文（contentHash）の複製を1件に畳む。
 * contentHash が空の古い問題は id 単位（=畳まない）で扱う。
 */
private fun Result<List<Question>>.distinctByContentHash(): Result<List<Question>> =
    map { questions -> questions.distinctBy { it.getContentHash().ifBlank { it.id } } }

class GetQuestionByIdUseCase @Inject constructor(
    private val repository: QuestionRepository
) {
    operator suspend fun invoke(id: String): Result<Question?> {
        return repository.getById(id)
    }
}

class CheckDuplicateQuestionUseCase @Inject constructor(
    private val repository: QuestionRepository
) {
    operator suspend fun invoke(learningSetId: String, question: Question): Boolean {
        return repository.findByContentHash(learningSetId, question.getContentHash()).getOrNull() != null
    }
}
