package com.example.ailearning.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ailearning.di.AppContainer
import com.example.ailearning.domain.model.QuestionWithStats
import com.example.ailearning.domain.usecase.DeleteQuestionUseCase
import com.example.ailearning.presentation.work.GenerationProgress
import com.example.ailearning.presentation.work.GenerationState
import com.example.ailearning.presentation.work.QuestionPrefetchScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 学習セットの問題一覧ページ用 ViewModel。
 *
 * - 問題と回答統計（正答率）を Room の Flow で監視し、生成・回答のたびに自動更新する
 * - 指定した問題数のバックグラウンド生成を WorkManager に依頼する
 * - 生成は20問ずつのチャンクで進み、チャンクが完成するごとに一覧へ追加される
 * - 生成中は一時停止でき、停止時点での進捗から「残りN問」を再開できる
 */
class QuestionListViewModel : ViewModel() {

    private val questionRepository = AppContainer.questionRepository
    private val deleteQuestionUseCase = AppContainer.deleteQuestionUseCase

    private val _items = MutableStateFlow<List<QuestionWithStats>>(emptyList())
    val items: StateFlow<List<QuestionWithStats>> = _items

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _generationState = MutableStateFlow(GenerationState.IDLE)
    val generationState: StateFlow<GenerationState> = _generationState

    private val _generationProgress = MutableStateFlow<GenerationProgress?>(null)
    val generationProgress: StateFlow<GenerationProgress?> = _generationProgress

    /** 一時停止・失敗後に再開できる残り問数（null は再開不要） */
    private val _resumableCount = MutableStateFlow<Int?>(null)
    val resumableCount: StateFlow<Int?> = _resumableCount

    private var loadedSetId: String? = null
    private var watchedSetId: String? = null
    private var lastGenerationState: GenerationState = GenerationState.IDLE

    /** 問題一覧の購読を開始する。DBが更新されると自動で反映される。 */
    fun load(learningSetId: String) {
        if (loadedSetId == learningSetId) return
        loadedSetId = learningSetId
        viewModelScope.launch {
            _isLoading.value = true
            questionRepository.observeQuestionsWithStats(learningSetId).collect { list ->
                _items.value = list
                _isLoading.value = false
            }
        }
    }

    /**
     * バックグラウンド生成の状態・進捗の監視を開始する。
     * 実行が終わったタイミングで最後の進捗から「残りN問」を再開候補として保持する。
     */
    fun watchGeneration(learningSetId: String) {
        if (watchedSetId == learningSetId) return
        watchedSetId = learningSetId
        viewModelScope.launch {
            QuestionPrefetchScheduler.observeGenerationState(AppContainer.appContext, learningSetId)
                .collect { state ->
                    when {
                        state == GenerationState.RUNNING ->
                            // 新しい実行が始まったら再開候補をクリア
                            if (lastGenerationState != GenerationState.RUNNING) {
                                _resumableCount.value = null
                            }
                        // 実行が終わった（完了/停止/失敗）→ 未完成分を再開候補にする
                        lastGenerationState == GenerationState.RUNNING -> {
                            val progress = _generationProgress.value
                            if (progress != null && progress.added < progress.total) {
                                _resumableCount.value = progress.total - progress.added
                            }
                        }
                    }
                    lastGenerationState = state
                    _generationState.value = state
                }
        }
        viewModelScope.launch {
            QuestionPrefetchScheduler.observeGenerationProgress(AppContainer.appContext, learningSetId)
                .collect { _generationProgress.value = it }
        }
    }

    /** 指定した問題数をバックグラウンドで生成する（WorkManager・ネットワーク接続時のみ）。 */
    fun requestGeneration(learningSetId: String, count: Int) {
        QuestionPrefetchScheduler.requestGeneration(AppContainer.appContext, learningSetId, count)
    }

    /** 実行中の生成を一時停止する。チャンク単位で保存済みの問題はそのまま残る。 */
    fun cancelGeneration(learningSetId: String) {
        QuestionPrefetchScheduler.cancelGeneration(AppContainer.appContext, learningSetId)
    }

    /** 一時停止した続き（残りN問）から生成を再開する。 */
    fun resumeGeneration(learningSetId: String) {
        val remaining = _resumableCount.value ?: return
        _resumableCount.value = null
        requestGeneration(learningSetId, remaining)
    }

    /** 問題を1件削除する。 */
    fun deleteQuestion(questionId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val question = questionRepository.getById(questionId).getOrNull()
            if (question == null) return@launch
            val result = deleteQuestionUseCase(question)
            if (result.isSuccess) {
                onDeleted()
            }
        }
    }
}
