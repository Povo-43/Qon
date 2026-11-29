package com.example.ailearning

import com.example.ailearning.data.local.db.Converters
import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {

    private val converters = Converters()

    @Test
    fun `リストを保存して復元できる`() {
        val paths = listOf("/data/materials/a.jpg", "/data/materials/b.jpg")
        val json = converters.toStringList(paths)
        assertEquals(paths, converters.fromStringList(json))
    }

    @Test
    fun `nullと空文字と空白は空リスト`() {
        assertEquals(emptyList<String>(), converters.fromStringList(null))
        assertEquals(emptyList<String>(), converters.fromStringList(""))
        assertEquals(emptyList<String>(), converters.fromStringList("   "))
    }

    @Test
    fun `空配列は空リスト`() {
        assertEquals(emptyList<String>(), converters.fromStringList("[]"))
        assertEquals("[]", converters.toStringList(emptyList()))
    }

    @Test
    fun `v1_6_14以前のGson形式のデータを読める`() {
        // Gson が書き出した形式と同一
        assertEquals(listOf("a", "b"), converters.fromStringList("""["a","b"]"""))
        assertEquals(listOf("/path/x.jpg"), converters.fromStringList("""["/path/x.jpg"]"""))
    }

    @Test
    fun `破損したJSONは空リストにフォールバックする`() {
        assertEquals(emptyList<String>(), converters.fromStringList("{oops"))
    }
}
