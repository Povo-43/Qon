package com.example.ailearning.data.remote.api

import com.example.ailearning.data.log.ApiCommunicationEntry
import com.example.ailearning.data.log.ApiCommunicationLog
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 全 API 通信のリクエスト/レスポンスをキャプチャし、
 * [ApiCommunicationLog] に記録する OkHttp インターセプター。
 *
 * `Response.peekBody()` を使用してレスポンスボディを消費せずに読み取るため、
 * 呼び出し側での response.body() 等の再利用を損なわない。
 */
class ApiCommunicationInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val startTime = System.currentTimeMillis()

        val response = chain.proceed(request)
        val durationMs = System.currentTimeMillis() - startTime

        // レスポンスボディを消費せずに読み取り（peekBody は内部でバッファリングする）
        val responseBody = response.peekBody(1000 * 1000)?.string()

        val provider = resolveProvider(request.url.toString().orEmpty())

        ApiCommunicationLog.add(
            ApiCommunicationEntry(
                provider = provider,
                method = request.method,
                url = request.url.toString(),
                statusCode = response.code,
                requestBody = null,
                responseBody = responseBody.takeIf { it?.isNotBlank() == true },
                durationMs = durationMs
            )
        )

        return response
    }

    private fun resolveProvider(url: String): String {
        return when {
            url.contains("openai.com", ignoreCase = true) -> "OpenAI"
            url.contains("anthropic.com", ignoreCase = true) -> "Anthropic"
            url.contains("googleapis.com", ignoreCase = true) -> "Gemini"
            else -> "Other"
        }
    }
}
