package com.example.ailearning

import com.example.ailearning.data.remote.api.QuestionPromptSections
import com.example.ailearning.domain.model.CategoryTrend
import com.example.ailearning.domain.model.GenerateQuestionsRequest
import com.example.ailearning.domain.model.LearningSet
import com.example.ailearning.domain.model.MaterialImage
import com.example.ailearning.domain.model.QuestionSummary
import com.example.ailearning.domain.model.QuestionTrendSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionPromptSectionsTest {

    private fun request(
        materialText: String = "",
        materialImages: List<MaterialImage> = emptyList(),
        trendSummary: QuestionTrendSummary? = null,
        previousQuestions: List<QuestionSummary> = emptyList()
    ) = GenerateQuestionsRequest(
        learningSet = LearningSet.create("セット", "数学", "微分法", "接線", ""),
        materialText = materialText,
        materialImages = materialImages,
        trendSummary = trendSummary,
        previousQuestions = previousQuestions
    )

    @Test
    fun `教材が空なら素材セクションは空`() {
        val section = QuestionPromptSections.material(request())
        assertEquals("", section)
    }

    @Test
    fun `教材メモと画像枚数がセクションに含まれる`() {
        val section = QuestionPromptSections.material(
            request(
                materialText = "p.40〜45 が範囲",
                materialImages = listOf(
                    MaterialImage("image/jpeg", "aaa"),
                    MaterialImage("image/jpeg", "bbb")
                )
            )
        )
        assertTrue(section.contains("【出題元の教材】"))
        assertTrue(section.contains("p.40〜45 が範囲"))
        assertTrue(section.contains("2枚"))
        assertTrue(section.contains("出題しないでください"))
    }

    @Test
    fun `傾向データがなければ傾向セクションは空`() {
        assertEquals("", QuestionPromptSections.trends(request()))
        assertEquals(
            "",
            QuestionPromptSections.trends(request(trendSummary = QuestionTrendSummary(0)))
        )
    }

    @Test
    fun `既出分野_難易度分布_正答率がセクションに含まれる`() {
        val trend = QuestionTrendSummary(
            totalQuestions = 24,
            categoryTrends = listOf(
                CategoryTrend("微分法", questionCount = 10, attempts = 100, correct = 88),
                CategoryTrend("積分", questionCount = 8, attempts = 50, correct = 20),
                CategoryTrend("極限", questionCount = 6, attempts = 0, correct = 0)
            ),
            difficultyCounts = mapOf(1 to 2, 2 to 5, 3 to 10, 4 to 6, 5 to 1)
        )
        val section = QuestionPromptSections.trends(request(trendSummary = trend))

        assertTrue(section.contains("24 問"))
        assertTrue(section.contains("微分法 10問"))
        assertTrue(section.contains("★3:10問"))
        assertTrue(section.contains("微分法 88%"))
        assertTrue(section.contains("積分 40%"))
        // 未回答の分野は正答率に含まれない
        assertFalse(section.contains("極限 0%"))
        // 弱点判定（60%未満）は 積分 のみ
        assertTrue(section.contains("弱点）: 積分"))
        assertFalse(section.contains("微分法）"))
    }
}
