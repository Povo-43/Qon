package com.example.ailearning.data.log

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LOG_TIME_FORMAT = SimpleDateFormat("yyyy/MM/dd HH:mm:ss.SSS", Locale.getDefault())

/**
 * API 通信履歴のエントリ。
 */
data class ApiCommunicationEntry(
    val timestamp: Long = System.currentTimeMillis(),
    val provider: String,
    val method: String,
    val url: String,
    val statusCode: Int?,
    val requestBody: String?,
    val responseBody: String?,
    val durationMs: Long? = null,
    val error: String? = null
) {
    val displayTime: String
        get() = LOG_TIME_FORMAT.format(Date(timestamp))

    val hasBody: Boolean
        get() = requestBody.isNullOrBlank().not() || responseBody.isNullOrBlank().not()
}

/**
 * 全 API プロバイダ共通の通信履歴ログ。
 * 各 API クライアントの [ApiCommunicationInterceptor] がここにエントリを追加する。
 *
 * - 直近 MAX_ENTRIES 件を保持し、古いものから捨てる
 * - [ApiCommunicationLogScreen] でフル表示・個別コピー・ファイル書き出しが可能
 */
object ApiCommunicationLog {

    private const val MAX_ENTRIES = 200

    private val _entries = MutableStateFlow<List<ApiCommunicationEntry>>(emptyList())
    val entries: StateFlow<List<ApiCommunicationEntry>> = _entries

    val count: Int
        get() = _entries.value.size

    fun add(entry: ApiCommunicationEntry) {
        _entries.update { (listOf(entry) + it).take(MAX_ENTRIES) }
    }

    fun clear() {
        _entries.value = emptyList()
    }

    /** 全エントリを人間が読めるテキスト形式で書き出す。 */
    fun exportText(): String {
        val sb = StringBuilder()
        sb.append("Qon API 通信履歴\n")
        sb.append("エクスポート日時: ${LOG_TIME_FORMAT.format(Date(System.currentTimeMillis()))}\n")
        sb.append("総エントリ数: ${_entries.value.size}\n")
        sb.append("=".repeat(60)).append("\n\n")

        _entries.value.reversed().forEachIndexed { index, entry ->
            sb.append("---- エントリ ${index + 1} / ${_entries.value.size} ----\n")
            sb.append("日時: ${entry.displayTime}\n")
            sb.append("プロバイダ: ${entry.provider}\n")
            sb.append("メソッド: ${entry.method}\n")
            sb.append("URL: ${entry.url}\n")
            entry.statusCode?.let {
                sb.append("ステータス: $it\n")
            }
            entry.durationMs?.let {
                sb.append("所要時間: ${it}ms\n")
            }
            entry.error?.let {
                sb.append("エラー: $it\n")
            }
            if (entry.requestBody?.isNotBlank() == true) {
                sb.append("\n[リクエストボディ]\n")
                sb.append(entry.requestBody)
                sb.append("\n")
            }
            if (entry.responseBody?.isNotBlank() == true) {
                sb.append("\n[レスポンスボディ]\n")
                sb.append(entry.responseBody)
                sb.append("\n")
            }
            sb.append("\n")
        }
        return sb.toString()
    }
}
