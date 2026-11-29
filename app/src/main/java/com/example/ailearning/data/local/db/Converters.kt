package com.example.ailearning.data.local.db

import androidx.room.TypeConverter
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Room の型変換。
 *
 * NOTE: Gson の TypeToken（匿名クラス + リフレクション）は R8 でジェネリック署名が
 * 削除されてクラッシュするため（v1.6.14 で発覚）、リフレクション不要の
 * kotlinx.serialization（明示的シリアライザ）を使用する。
 * JSON 形式（["a","b"]）は Gson と同一なので、既存カラムのデータもそのまま読める。
 */
class Converters {
    private val stringListSerializer = ListSerializer(String.serializer())

    @TypeConverter
    fun fromStringList(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        return runCatching { Json.decodeFromString(stringListSerializer, value) }
            .getOrDefault(emptyList())
    }

    @TypeConverter
    fun toStringList(list: List<String>): String {
        return Json.encodeToString(stringListSerializer, list)
    }
}
