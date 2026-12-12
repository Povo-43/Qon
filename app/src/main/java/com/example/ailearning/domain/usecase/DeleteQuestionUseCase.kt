package com.example.ailearning.domain.usecase

import com.example.ailearning.domain.model.Question
import com.example.ailearning.domain.repository.QuestionRepository
import javax.inject.Inject

/** 問題を1件削除する。 */
class DeleteQuestionUseCase @Inject constructor(
    private val repository: QuestionRepository
) {
    operator suspend fun invoke(question: Question): Result<Int> {
        return repository.delete(question)
    }
}
