package com.example.ailearning.data.remote.model

// NOTE: これらの DTO は Gson（converter-gson）で送受信される。
// マルチモーダル（画像添付）のため content を Any?（String または parts 配列）にしているため、
// kotlinx.serialization は使わない。

data class OpenAiChatRequest(
    val model: String,
    val messages: List<OpenAiMessage>,
    val temperature: Double = 0.7,
    val response_format: OpenAiResponseFormat? = null,
    val max_tokens: Int? = null
)

/**
 * content はテキスト文字列、またはマルチモーダル parts 配列
 * （[OpenAiContentPart] のリスト）のいずれかを許容する。
 */
data class OpenAiMessage(
    val role: String,
    val content: Any?
)

/** OpenAI互換 API のマルチモーダル content part */
data class OpenAiContentPart(
    val type: String,  // "text" / "image_url"
    val text: String? = null,
    val image_url: OpenAiImageUrl? = null
) {
    companion object {
        fun text(text: String) = OpenAiContentPart(type = "text", text = text)
        fun imageBase64(mimeType: String, base64Data: String) = OpenAiContentPart(
            type = "image_url",
            image_url = OpenAiImageUrl(url = "data:$mimeType;base64,$base64Data")
        )
    }
}

data class OpenAiImageUrl(
    val url: String
)

data class OpenAiResponseFormat(
    val type: String
)

data class OpenAiChatResponse(
    val choices: List<OpenAiChoice> = emptyList(),
    val usage: OpenAiUsage? = null
)

data class OpenAiChoice(
    val message: OpenAiMessage
)

data class OpenAiUsage(
    val total_tokens: Int = 0
)
