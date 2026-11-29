package com.example.ailearning.data.remote.api

import com.example.ailearning.domain.model.GenerateQuestionsRequest

/**
 * 問題生成プロンプトの共通セクション。
 * 3プロバイダ（Gemini / OpenAI互換 / Anthropic）で同じ情報を渡すためのレンダリング。
 */
internal object QuestionPromptSections {

    /** 出題元教材（テキストメモ + 添付画像）のセクション。教材がなければ空文字。 */
    fun material(request: GenerateQuestionsRequest): String {
        val text = request.materialText.trim()
        val imageCount = request.materialImages.size
        if (text.isEmpty() && imageCount == 0) return ""

        val lines = mutableListOf("【出題元の教材】")
        if (text.isNotEmpty()) {
            lines += "(教材メモ)"
            lines += text
        }
        if (imageCount > 0) {
            if (text.isNotEmpty()) lines += ""
            lines += "(教材画像: ${imageCount}枚を添付)"
        }
        lines += ""
        lines += "→ これらの教材に書かれている内容・用語・定義・数値の範囲から出題してください。" +
            "教材に含まれない発展的な内容は出題しないでください。"
        return lines.joinToString("\n")
    }

    /** 既出問題の傾向（分野別出題数・難易度分布・分野別正答率）のセクション。データがなければ空文字。 */
    fun trends(request: GenerateQuestionsRequest): String {
        val trend = request.trendSummary ?: return ""
        if (trend.totalQuestions <= 0) return ""

        val lines = mutableListOf("【既出問題の傾向】（現在 ${trend.totalQuestions} 問を保有）")

        if (trend.categoryTrends.isNotEmpty()) {
            lines += "- 分野別の出題数: " + trend.categoryTrends.joinToString(", ") {
                "${it.category} ${it.questionCount}問"
            }
        }

        val difficulty = (1..5).joinToString(" / ") { level ->
            "★${level}:${trend.difficultyCounts[level] ?: 0}問"
        }
        lines += "- 難易度の分布: $difficulty"

        val accuracies = trend.categoryTrends.mapNotNull { t ->
            t.accuracy?.let { acc -> "${t.category} ${"%.0f".format(acc * 100)}%" }
        }
        if (accuracies.isNotEmpty()) {
            lines += "- 分野別の正答率（学習者の知識の傾向）: " + accuracies.joinToString(", ")
            val weak = trend.categoryTrends.filter { (it.accuracy ?: 1.0) < 0.6 }.map { it.category }
            if (weak.isNotEmpty()) {
                lines += "  ※ 特に正答率の低い分野（弱点）: " + weak.joinToString(", ")
            }
        }

        lines += "→ 出題のヒント: 出題数が少ない分野や正答率の低い分野（弱点）を重点的に出題し、" +
            "弱点分野の解説はより丁寧にしてください。難易度の偏りも埋めるように。" +
            "ただし既出問題そのものとの重複は避けてください。"
        return lines.joinToString("\n")
    }
}
