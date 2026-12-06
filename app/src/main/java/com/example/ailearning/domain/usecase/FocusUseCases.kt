package com.example.ailearning.domain.usecase

import com.example.ailearning.data.local.prefs.SettingsPreferences
import com.example.ailearning.domain.model.AnswerHistory
import com.example.ailearning.domain.model.Question
import com.example.ailearning.domain.model.QuestionWithStats
import com.example.ailearning.domain.repository.AnswerHistoryRepository
import com.example.ailearning.domain.repository.LearningSetRepository
import com.example.ailearning.domain.repository.QuestionRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * ゲートで出す問題と、その取得状況。
 *
 * @param question 出題する問題。用意できなければ null（呼び出し側はフェイルオープンする）
 * @param setId 出題元の学習セットID
 * @param poolExhausted 新規に 出せる問題が無く、既出の問題を再利用した場合 true。
 *                      呼び出し側はこれを見て問題の自動補充を依頼できる
 */
data class FocusGateQuestion(
    val question: Question?,
    val setId: String?,
    val poolExhausted: Boolean
)

/**
 * ゲートで出す問題を1問取得する。
 *
 * - 設定で学習セットが指定されていればそこから（複数指定可）
 * - 未指定なら問題が存在するすべてのセットから自動選択
 * - 指定されたすべてのセットを総合し、回答統計に基づく重み付けで選ぶ:
 *   - 答えたことのない問題を最優先
 *   - 誤答の多い問題はそれなりに出す（復習価値）
 *   - 毎回正解している問題はほとんど出さない
 * - 加えて、最近出題した問題（recent）とこのゲート内の表示済みIDは除外する
 * - どうしても新規が無い（問題数が少ない）場合のみ既出の問題を再利用する
 */
class GetFocusGateQuestionUseCase @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val learningSetRepository: LearningSetRepository,
    private val settingsPreferences: SettingsPreferences
) {
    suspend operator fun invoke(excludeIds: Set<String> = emptySet()): FocusGateQuestion {
        val setIds = effectiveSetIds()
            ?: return FocusGateQuestion(null, null, poolExhausted = false)

        // すべての対象セットから問題を引き、同一問題の重複登録を排除して総合プールを作る
        val allCandidates = mutableListOf<QuestionWithStats>()
        for (setId in setIds) {
            allCandidates.addAll(questionRepository.getQuestionsWithStats(setId, FETCH_LIMIT).getOrDefault(emptyList()))
        }
        val candidates = allCandidates.distinctBy { it.question.id }
        if (candidates.isEmpty()) return FocusGateQuestion(null, null, poolExhausted = false)

        val recent = settingsPreferences.getFocusRecentQuestionIdList() // 古い順

        // 最近出題した問題を避けたいが、問題数が少ないとすべて除外して候補が0になる。
        // そのため「最近 N 問を除外」の N を、候補が出るまで1つずつ減らしていく。
        // 古い出題済み問題から順に復活させるため、同じ問題が短期間で繰り返し出るのを防ぐ。
        val maxRecent = recent.size
        for (i in 0..maxRecent) {
            // i=0 は最近maxRecent件（=すべて）を除外、i=maxRecent は0件除外（＝このゲート内のみ）
            val recentExclude = recent.takeLast(maxRecent - i).toSet()
            val combined = excludeIds + recentExclude
            val picked = QuestionSelectionPolicy.selectOne(candidates, combined)
            if (picked != null) {
                return FocusGateQuestion(picked, picked.learningSetId, poolExhausted = i > 0)
            }
        }

        // ここには到達しないはずだが、念のためランダム（=問題が極端に少ない）
        val fallback = candidates.random()
        return FocusGateQuestion(fallback.question, fallback.question.learningSetId, poolExhausted = true)
    }

    /** ゲートの出題元セットID一覧。未指定なら問題があるすべてのアクティブセット。 */
    private suspend fun effectiveSetIds(): List<String>? {
        val configured = settingsPreferences.focusLearningSetIds
        val ids = if (configured.isNotEmpty()) configured else findSetIdsWithQuestions()
        return ids.takeIf { it.isNotEmpty() }
    }

    private suspend fun findSetIdsWithQuestions(): List<String> {
        val sets = runCatching { learningSetRepository.getAllActive().first() }
            .getOrDefault(emptyList())
        val result = mutableListOf<String>()
        for (set in sets) {
            val count = questionRepository.countByLearningSet(set.id).getOrDefault(0)
            if (count > 0) result.add(set.id)
        }
        return result
    }

    companion object {
        /** 1セットあたりの取得で引く問題数。多めに引いて除外後の選択肢を確保する */
        private const val FETCH_LIMIT = 100
    }
}

/**
 * 正解したアプリだけの解除セッションを開始する（v1.6.3 からアプリごと）。
 * 有効期間の設定が「次のロックまで」なら期限なし（ロックで無効化）、
 * 分指定ならその時刻まで有効。他のアプリの解除状態には影響しない。
 */
class GrantFocusUnlockUseCase @Inject constructor(
    private val settingsPreferences: SettingsPreferences
) {
    suspend operator fun invoke(packageName: String) {
        val durationMinutes = settingsPreferences.focusUnlockDurationMinutes
        val until = if (durationMinutes <= 0) 0L else System.currentTimeMillis() + durationMinutes * 60_000L
        settingsPreferences.setPackageUnlocked(packageName, until)
        settingsPreferences.incrementFocusUnlockCount()
    }
}

/**
 * ゲートでの回答を学習履歴に記録する（統計に反映される）。
 */
class RecordFocusAnswerUseCase @Inject constructor(
    private val answerHistoryRepository: AnswerHistoryRepository
) {
    suspend operator fun invoke(question: Question, selected: Int, isCorrect: Boolean, responseTimeMs: Long) {
        runCatching {
            answerHistoryRepository.insert(
                AnswerHistory(
                    questionId = question.id,
                    learningSetId = question.learningSetId,
                    selectedAnswer = selected,
                    isCorrect = isCorrect,
                    responseTimeMs = responseTimeMs,
                    sessionId = "focus_${System.currentTimeMillis() / 60_000}",
                    source = SOURCE_FOCUS_LOCK
                )
            )
        }
    }

    companion object {
        const val SOURCE_FOCUS_LOCK = "focus_lock"
    }
}
