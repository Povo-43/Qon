package com.example.ailearning.domain.repository

import com.example.ailearning.domain.model.Question
import com.example.ailearning.domain.model.QuestionWithStats
import kotlinx.coroutines.flow.Flow

interface QuestionRepository {
    suspend fun insertAll(questions: List<Question>): Result<List<Long>>
    suspend fun insert(question: Question): Result<Long>
    suspend fun update(question: Question): Result<Int>
    suspend fun delete(question: Question): Result<Int>

    /** 問題一覧ページ用。DB変更を自動反映する。 */
    fun observeQuestionsWithStats(learningSetId: String): Flow<List<QuestionWithStats>>

    /** 出題選択用。ランダム順で回答統計付きの問題を返す。 */
    suspend fun getQuestionsWithStats(learningSetId: String, limit: Int): Result<List<QuestionWithStats>>

    /** 出題選択用。複数の学習セットからランダム順で回答統計付きの問題を返す。 */
    suspend fun getQuestionsWithStats(learningSetIds: List<String>, limit: Int): Result<List<QuestionWithStats>>
    suspend fun getRandomQuestions(learningSetId: String, limit: Int): Result<List<Question>>
    suspend fun getRandomQuestions(learningSetId: String, limit: Int, excludeIds: List<String>): Result<List<Question>>
    suspend fun getQuestionsByCategory(learningSetId: String, category: String, limit: Int): Result<List<Question>>
    suspend fun getQuestionsByCategory(learningSetId: String, category: String, limit: Int, excludeIds: List<String>): Result<List<Question>>
    suspend fun getQuestionsByDifficulty(learningSetId: String, difficulty: Int, limit: Int): Result<List<Question>>
    suspend fun getQuestionsByDifficulty(learningSetId: String, difficulty: Int, limit: Int, excludeIds: List<String>): Result<List<Question>>
    suspend fun getRecentQuestions(learningSetId: String, limit: Int): Result<List<Question>>
    suspend fun getWeakQuestions(learningSetId: String, limit: Int): Result<List<Question>>
    suspend fun getWeakQuestions(learningSetId: String, limit: Int, excludeIds: List<String>): Result<List<Question>>
    suspend fun getById(id: String): Result<Question?>
    fun getAllByLearningSet(learningSetId: String): Flow<List<Question>>
    suspend fun countByLearningSet(learningSetId: String): Result<Int>

    /** まだ一度も答えていない問題の数（バックグラウンド補充の判断用） */
    suspend fun countUnansweredByLearningSet(learningSetId: String): Result<Int>
    suspend fun findByContentHash(learningSetId: String, hash: String): Result<Question?>
}
