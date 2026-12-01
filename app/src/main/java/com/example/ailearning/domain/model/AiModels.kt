package com.example.ailearning.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class GenerateQuestionsRequest(
    val learningSet: LearningSet,
    val count: Int = 10,
    val difficultyStart: Int = 1,
    val difficultyEnd: Int = 5,
    val categories: List<String> = emptyList(),
    val excludeQuestionIds: List<String> = emptyList(),
    val previousQuestions: List<QuestionSummary> = emptyList(),
    /** 出題元の教材メモ（自由記述）。空なら未指定。 */
    val materialText: String = "",
    /** 出題元の教材画像（base64）。空なら添付なし。 */
    val materialImages: List<MaterialImage> = emptyList(),
    /** 既出問題の傾向（分野別出題数・難易度分布・分野別正答率）。 */
    val trendSummary: QuestionTrendSummary? = null,
    /** 生成1回あたりの最大出力トークン数。null ならプロバイダ既定値。 */
    val maxTokens: Int? = null
)

@Serializable
data class QuestionSummary(
    val questionText: String,
    val category: String,
    val difficulty: Int
)

/** プロンプトに添付する教材画像 */
@Serializable
data class MaterialImage(
    val mimeType: String,
    val base64Data: String
)

/** 既出問題の傾向サマリー（問題生成プロンプトに渡す） */
@Serializable
data class QuestionTrendSummary(
    val totalQuestions: Int,
    /** 分野別の出題数と正答データ（出題数の多い順） */
    val categoryTrends: List<CategoryTrend> = emptyList(),
    /** 難易度 → 出題数 */
    val difficultyCounts: Map<Int, Int> = emptyMap()
)

@Serializable
data class CategoryTrend(
    val category: String,
    val questionCount: Int,
    val attempts: Int = 0,
    val correct: Int = 0
) {
    /** 分野別正答率（0.0..1.0）。未回答なら null */
    val accuracy: Double?
        get() = if (attempts > 0) correct.toDouble() / attempts else null
}

@Serializable
data class GenerateQuestionsResponse(
    val questions: List<GeneratedQuestion>,
    val modelUsed: String,
    val tokensUsed: Int
)

@Serializable
data class GeneratedQuestion(
    val questionText: String,
    val options: List<String>,  // 4つ
    val correctAnswer: Int,     // 0-3
    val explanation: String,
    val difficulty: Int,        // 1-5
    val category: String
) {
    fun toQuestion(learningSetId: String, modelUsed: String): Question {
        return Question(
            learningSetId = learningSetId,
            questionText = questionText,
            optionA = options.getOrNull(0) ?: "",
            optionB = options.getOrNull(1) ?: "",
            optionC = options.getOrNull(2) ?: "",
            optionD = options.getOrNull(3) ?: "",
            correctAnswer = correctAnswer,
            explanation = explanation,
            difficulty = difficulty.coerceIn(Question.DIFFICULTY_MIN, Question.DIFFICULTY_MAX),
            category = category,
            source = Question.SOURCE_AI,
            aiModelUsed = modelUsed,
            duplicateCheck = DuplicateCheck(
                contentHash = questionText.hashCode().toString(),
                optionsHash = options.joinToString("|").hashCode().toString()
            )
        )
    }
}

@Serializable
data class AnalyzeLearningRequest(
    val learningSet: LearningSet,
    val recentHistories: List<AnswerHistory>,
    val categoryStats: List<CategoryStatistics>,
    val difficultyStats: List<DifficultyStatistics>,
    val analysisType: String  // "weakness" / "trend" / "recommendation"
)

@Serializable
data class AnalyzeLearningResponse(
    val analysis: String,       // JSON形式
    val modelUsed: String,
    val tokensUsed: Int
)

// OpenAI API Models
@Serializable
data class OpenAiChatRequest(
    val model: String,
    val messages: List<OpenAiMessage>,
    val temperature: Double = 0.7,
    val max_tokens: Int? = null,
    val response_format: OpenAiResponseFormat? = null
)

@Serializable
data class OpenAiMessage(
    val role: String,  // "system" / "user" / "assistant"
    val content: String
)

@Serializable
data class OpenAiResponseFormat(
    val type: String = "json_object"
)

@Serializable
data class OpenAiChatResponse(
    val id: String,
    val choices: List<OpenAiChoice>,
    val usage: OpenAiUsage
)

@Serializable
data class OpenAiChoice(
    val message: OpenAiMessage,
    val finish_reason: String
)

@Serializable
data class OpenAiUsage(
    val prompt_tokens: Int,
    val completion_tokens: Int,
    val total_tokens: Int
)

// Anthropic API Models
@Serializable
data class AnthropicRequest(
    val model: String,
    val max_tokens: Int,
    val messages: List<AnthropicMessage>,
    val system: String? = null,
    val temperature: Double = 0.7
)

@Serializable
data class AnthropicMessage(
    val role: String,  // "user" / "assistant"
    val content: String
)

@Serializable
data class AnthropicResponse(
    val id: String,
    val content: List<AnthropicContent>,
    val usage: AnthropicUsage
)

@Serializable
data class AnthropicContent(
    val type: String,  // "text"
    val text: String
)

@Serializable
data class AnthropicUsage(
    val input_tokens: Int,
    val output_tokens: Int
)

// Google Gemini API Models
@Serializable
data class GeminiRequest(
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig? = null,
    val safetySettings: List<GeminiSafetySetting>? = null
)

@Serializable
data class GeminiContent(
    val role: String,  // "user" / "model"
    val parts: List<GeminiPart>
)

@Serializable
data class GeminiPart(
    val text: String
)

@Serializable
data class GeminiGenerationConfig(
    val temperature: Double = 0.7,
    val maxOutputTokens: Int? = null,
    val responseMimeType: String = "application/json"
)

@Serializable
data class GeminiSafetySetting(
    val category: String,
    val threshold: String
)

@Serializable
data class GeminiResponse(
    val candidates: List<GeminiCandidate>,
    val usageMetadata: GeminiUsageMetadata?
)

@Serializable
data class GeminiCandidate(
    val content: GeminiContent,
    val finishReason: String
)

@Serializable
data class GeminiUsageMetadata(
    val promptTokenCount: Int,
    val candidatesTokenCount: Int,
    val totalTokenCount: Int
)
