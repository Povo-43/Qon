package com.example.ailearning.data.log

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Call
import okhttp3.EventListener
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LOG_TIME_FORMAT = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

/**
 * 問題生成の進行状況をUIに見せるための軽量ログシンク。
 *
 * - APIクライアント（OkHttp EventListener）・UseCase・ViewModel・Worker から行を追加する
 * - ローディング表示などは [entries] を購読して最新の数行を出す
 * - 追加した内容はそのまま Logcat にも出力するのでデバッグにも使える
 */
object GenerationLog {

    private const val TAG = "GenerationLog"

    /** UIに出すときの保持上限（古いものから捨てる） */
    private const val MAX_ENTRIES = 120

    /** 1行分のログ。 */
    data class Entry(val timestamp: Long, val message: String) {
        /** 「HH:mm:ss  メッセージ」形式の表示用テキスト。 */
        val display: String
            get() = "${LOG_TIME_FORMAT.format(Date(timestamp))}  $message"
    }

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries

    /** 最新の1行。バナーなど「いまの状態」だけを見せたい場所用。 */
    val latest: Entry?
        get() = _entries.value.lastOrNull()

    /** 1行追加する。Logcat にも同じ内容を出力する。 */
    fun log(message: String) {
        val entry = Entry(System.currentTimeMillis(), message)
        _entries.update { (it + entry).takeLast(MAX_ENTRIES) }
        try {
            Log.i(TAG, message)
        } catch (_: Exception) {
            // テスト環境など android.util.Log が利用できない場合は無視
        }
    }

    /** 新しい生成を始めるときにログを空にする。 */
    fun clear() {
        _entries.value = emptyList()
    }

    /** 例外メッセージなどを1行・短めに切り出して表示用に整える。 */
    fun short(message: String?, max: Int = 90): String {
        val oneLine = message?.lineSequence()?.firstOrNull { it.isNotBlank() } ?: "不明なエラー"
        return if (oneLine.length <= max) oneLine else oneLine.take(max) + "…"
    }
}

/**
 * AI API 通信の進捗を [GenerationLog] に流す OkHttp イベントリスナー。
 *
 * ストリーミング無しの API では応答が完成するまでサーバーから何も返ってこないため、
 * 「送信中 → 思考中 → 受信中」をイベントの到着で表現する:
 * - callStart        … 接続してリクエストを送り始めた
 * - requestBodyEnd   … リクエスト送信完了。以降はモデルが応答を作成している（思考中）
 * - responseHeadersStart … サーバーから応答が返り始めた
 * - callFailed       … 通信エラー
 */
class AiHttpEventListener(private val label: String) : EventListener() {

    override fun callStart(call: Call) {
        GenerationLog.log("送信中… ($label)")
    }

    override fun requestBodyEnd(call: Call, byteCount: Long) {
        GenerationLog.log("思考中… AIが応答を作成しています ($label)")
    }

    override fun responseHeadersStart(call: Call) {
        GenerationLog.log("応答を受信中… ($label)")
    }

    override fun responseBodyEnd(call: Call, byteCount: Long) {
        GenerationLog.log("受信完了・解析中… (${byteCount}B, $label)")
    }

    override fun callFailed(call: Call, ioe: IOException) {
        GenerationLog.log("✖ 通信エラー ($label): ${GenerationLog.short(ioe.message)}")
    }
}
