package com.example.ailearning.data.local.file

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.ailearning.domain.model.MaterialImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

/**
 * 出題元となる教材画像の保存・読み込みを担う。
 *
 * - 保存時: ピッカーで選ばれた URI を内部ストレージにコピーし、
 *   プロンプト送信に耐えるサイズにダウンサンプル + JPEG圧縮する
 * - 読み込み時: 保存済みファイルを base64 に変換して API リクエストに添付できる形で返す
 *
 * LearningSet.materialImages にはここで保存したファイルの絶対パスが入る。
 */
class MaterialImageStore @Inject constructor(
    private val context: Context
) {

    /** 学習セットごとの保存ディレクトリ */
    private fun dirFor(learningSetId: String): File =
        File(File(context.filesDir, ROOT_DIR), learningSetId).apply { mkdirs() }

    /**
     * 選択された画像を内部ストレージに保存し、保存先パスの一覧を返す。
     * 失敗した画像はスキップされる（全件失敗時のみ failure）。
     */
    suspend fun saveFromUris(learningSetId: String, uris: List<Uri>): Result<List<String>> =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext Result.success(emptyList())
            val dir = dirFor(learningSetId)
            val saved = mutableListOf<String>()
            var lastError: Exception? = null
            for (uri in uris) {
                try {
                    val bytes = readBytes(uri) ?: continue
                    val file = File(dir, "${UUID.randomUUID()}.jpg")
                    file.outputStream().use { out ->
                        decodeDownscaled(bytes)?.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                            ?: error("画像をデコードできませんでした")
                    }
                    saved.add(file.absolutePath)
                } catch (e: Exception) {
                    lastError = e
                }
            }
            if (saved.isEmpty()) {
                Result.failure(lastError ?: Exception("画像を保存できませんでした"))
            } else {
                Result.success(saved)
            }
        }

    /** 保存済み教材画像を削除する（存在しないパスは無視）。 */
    suspend fun delete(paths: List<String>) = withContext(Dispatchers.IO) {
        paths.forEach { path ->
            val file = File(path)
            // 自分が管理するディレクトリ配下のファイルのみ削除する
            if (file.absolutePath.startsWith(File(context.filesDir, ROOT_DIR).absolutePath)) {
                file.delete()
            }
        }
    }

    /**
     * 保存済み教材画像を読み込み、プロンプト添付用の [MaterialImage] に変換する。
     * 欠損ファイルはスキップし、最大 [MAX_PROMPT_IMAGES] 枚まで添付する。
     */
    suspend fun loadMaterialImages(paths: List<String>): List<MaterialImage> =
        withContext(Dispatchers.IO) {
            paths.take(MAX_PROMPT_IMAGES).mapNotNull { path ->
                val file = File(path)
                if (!file.exists() || file.length() > MAX_FILE_BYTES) return@mapNotNull null
                runCatching {
                    MaterialImage(
                        mimeType = "image/jpeg",
                        base64Data = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                    )
                }.getOrNull()
            }
        }

    private fun readBytes(uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull()

    /** 長辺 [MAX_DIMENSION] px に収まるようダウンサンプルしてデコードする。 */
    private fun decodeDownscaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= MAX_DIMENSION ||
            bounds.outHeight / (sampleSize * 2) >= MAX_DIMENSION
        ) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    companion object {
        private const val ROOT_DIR = "learning_materials"

        /** 保存時の JPEG 品質 */
        private const val JPEG_QUALITY = 82

        /** 保存時の長辺上限（px） */
        private const val MAX_DIMENSION = 1600

        /** プロンプトに添付する最大枚数（UIのピッカー上限もこの値）。 */
        const val MAX_PROMPT_IMAGES = 10

        /** 添付をスキップするファイルサイズ上限（異常な大容量ファイルの保険） */
        private const val MAX_FILE_BYTES = 8L * 1024 * 1024
    }
}
