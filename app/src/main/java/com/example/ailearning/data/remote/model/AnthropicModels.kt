package com.example.ailearning.data.remote.model

// NOTE: これらの DTO は Gson（converter-gson）で送受信される。
// マルチモーダル（画像添付）のため content を Any?（文字列 または ブロック配列）にしているため、
// kotlinx.serialization は使わない。

data class AnthropicRequest(
    val model: String,
    val max_tokens: Int,
    val messages: List<AnthropicMessage>,
    val system: String? = null,
    val temperature: Double = 0.7
)

/**
 * content は文字列、またはマルチモーダルブロック配列
 * （[AnthropicContent] のリスト）のいずれかを許容する。
 */
data class AnthropicMessage(
    val role: String,
    val content: Any?
)

data class AnthropicResponse(
    val content: List<AnthropicContent> = emptyList(),
    val usage: AnthropicUsage? = null
)

/** Anthropic API の content block（text または image） */
data class AnthropicContent(
    val type: String = "text",  // "text" / "image"
    val text: String? = null,
    val source: AnthropicImageSource? = null
) {
    companion object {
        fun text(text: String) = AnthropicContent(type = "text", text = text)
        fun imageBase64(mimeType: String, base64Data: String) = AnthropicContent(
            type = "image",
            source = AnthropicImageSource(
                type = "base64",
                media_type = mimeType,
                data = base64Data
            )
        )
    }
}

data class AnthropicImageSource(
    val type: String,      // "base64"
    val media_type: String,
    val data: String
)

data class AnthropicUsage(
    val input_tokens: Int = 0,
    val output_tokens: Int = 0
)
