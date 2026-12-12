package com.example.ailearning.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ailearning.domain.model.LearningSet
import com.example.ailearning.domain.model.Question
import com.example.ailearning.domain.usecase.CreateLearningSetUseCase
import com.example.ailearning.domain.usecase.DeleteLearningSetUseCase
import com.example.ailearning.domain.usecase.GetLearningSetsUseCase
import com.example.ailearning.domain.usecase.ImportQuestionsResult
import com.example.ailearning.domain.usecase.ImportQuestionsUseCase
import com.example.ailearning.domain.usecase.UpdateLearningSetUseCase
import com.example.ailearning.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class LearningSetViewModel : ViewModel() {
    private val getLearningSetsUseCase = AppContainer.getLearningSetsUseCase
    private val createLearningSetUseCase = AppContainer.createLearningSetUseCase
    private val updateLearningSetUseCase = AppContainer.updateLearningSetUseCase
    private val deleteLearningSetUseCase = AppContainer.deleteLearningSetUseCase
    private val materialImageStore = AppContainer.materialImageStore
    private val importQuestionsUseCase = AppContainer.importQuestionsUseCase

    private val _learningSets = MutableStateFlow<List<LearningSet>>(emptyList())
    val learningSets: StateFlow<List<LearningSet>> = _learningSets

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting

    private val _importResult = MutableStateFlow<ImportQuestionsResult?>(null)
    val importResult: StateFlow<ImportQuestionsResult?> = _importResult

    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError

    init {
        // RoomのFlowは一度購読すればDB変更を自動反映する
        viewModelScope.launch {
            _isLoading.value = true
            getLearningSetsUseCase().collect { sets ->
                _learningSets.value = sets
                _isLoading.value = false
            }
        }
    }

    suspend fun createLearningSet(
        name: String,
        subject: String,
        category: String,
        unit: String,
        scope: String,
        materialText: String = "",
        materialImageUris: List<Uri> = emptyList()
    ): Result<LearningSet> {
        _error.value = null
        val result = createLearningSetUseCase(name, subject, category, unit, scope, materialText)
        if (result.isFailure) {
            _error.value = result.exceptionOrNull()?.message ?: "学習セットの作成に失敗しました"
            return result
        }

        val set = result.getOrThrow()

        // 選択された教材画像を内部ストレージに保存して紐付ける
        if (materialImageUris.isNotEmpty()) {
            materialImageStore.saveFromUris(set.id, materialImageUris)
                .onSuccess { paths ->
                    updateLearningSetUseCase(set.copy(materialImages = paths))
                }
                .onFailure { e ->
                    _error.value = "教材画像を保存できませんでした: ${e.message}"
                }
        }

        // 作成直後に裏でAI問題を事前生成しておく
        com.example.ailearning.presentation.work.QuestionPrefetchScheduler.requestPrefetch(
            com.example.ailearning.di.AppContainer.appContext, set.id
        )
        return Result.success(set)
    }

    /**
     * 学習セットを更新する（教材メモ・教材画像を含む）。
     *
     * @param keptImagePaths 削除されずに残る既存の教材画像パス
     * @param removedImagePaths ユーザーが削除した既存の教材画像パス（ファイルも削除する）
     * @param newImageUris 新しく追加された教材画像（内容URI）
     * @return 更新に成功したら true
     */
    suspend fun updateLearningSet(
        set: LearningSet,
        materialText: String = set.materialText,
        keptImagePaths: List<String> = set.materialImages,
        removedImagePaths: List<String> = emptyList(),
        newImageUris: List<Uri> = emptyList()
    ): Boolean {
        _isLoading.value = true
        _error.value = null
        try {
            // 新規画像を保存
            val newPaths = if (newImageUris.isEmpty()) {
                emptyList()
            } else {
                materialImageStore.saveFromUris(set.id, newImageUris).getOrElse {
                    _error.value = "教材画像を保存できませんでした: ${it.message}"
                    return false
                }
            }

            // 削除された画像のファイルを片付ける
            if (removedImagePaths.isNotEmpty()) {
                materialImageStore.delete(removedImagePaths)
            }

            val result = updateLearningSetUseCase(
                set.copy(
                    materialText = materialText,
                    materialImages = keptImagePaths + newPaths
                )
            )
            if (result.isFailure) {
                _error.value = result.exceptionOrNull()?.message ?: "更新に失敗しました"
                return false
            }
            return true
        } finally {
            _isLoading.value = false
        }
    }

    fun deleteLearningSet(id: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            // 教材画像ファイルを先に片付ける
            findById(id)?.let { set ->
                if (set.materialImages.isNotEmpty()) {
                    materialImageStore.delete(set.materialImages)
                }
            }
            val result = deleteLearningSetUseCase(id)
            if (result.isSuccess) {
                onDeleted()
            } else {
                _error.value = result.exceptionOrNull()?.message ?: "削除に失敗しました"
            }
            _isLoading.value = false
        }
    }

    fun findById(id: String): LearningSet? = _learningSets.value.firstOrNull { it.id == id }

    /**
     * テキスト貼り付けから問題を読み込み、指定した学習セットに保存する。
     */
    suspend fun importQuestionsFromText(learningSetId: String, text: String): ImportQuestionsResult {
        _isImporting.value = true
        _importError.value = null
        _importResult.value = null
        return try {
            val result = importQuestionsUseCase(learningSetId, text)
            _importResult.value = result
            result
        } catch (e: Exception) {
            val message = e.message ?: "問題の読み込みに失敗しました"
            _importError.value = message
            throw e
        } finally {
            _isImporting.value = false
        }
    }
}
