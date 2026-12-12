package com.example.ailearning.presentation.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ailearning.data.log.ApiCommunicationEntry
import com.example.ailearning.data.log.ApiCommunicationLog
import com.example.ailearning.presentation.ui.components.AppTopBar
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val FILE_TIME_FORMAT = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())

/**
 * API 通信履歴をフル表示する画面。
 *
 * - 一覧：日時・プロバイダ・メソッド・ステータス・URL の要約
 * - エントリをタップ：リクエスト/レスポンスボディを詳細表示
 * - 「コピー」：対象のレスポンスボディをクリップボードへ
 * - 「ファイルに書き出し」：全エントリをテキストファイルとして保存
 */
@Composable
fun ApiCommunicationLogScreen(
    onBack: () -> Unit,
    context: Context = LocalContext.current
) {
    val entries = ApiCommunicationLog.entries.collectAsState().value
    val scope = rememberCoroutineScope()

    var selectedEntry by remember { mutableStateOf<ApiCommunicationEntry?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }

    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    fun copyToClipboard(label: String, text: String?): Unit {
        if (text.isNullOrBlank()) return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        scope.launch {
            Toast.makeText(context, "クリップボードにコピーしました", Toast.LENGTH_SHORT).show()
        }
        return Unit
    }

    fun exportToFile() {
        val fileName = "api_communication_log_${FILE_TIME_FORMAT.format(Date(System.currentTimeMillis()))}.log"
        val text = ApiCommunicationLog.exportText()

        val savedUri = runCatching {
            val uri = insertDownloadsFile(context, fileName) ?: return@runCatching null
            context.contentResolver.openOutputStream(uri)!!.use { os ->
                os.write(text.toByteArray(StandardCharsets.UTF_8))
            }
            uri
        }.getOrNull()

        savedUri?.let { uri ->
            scope.launch {
                Toast.makeText(context, "ダウンロードフォルダーに保存しました", Toast.LENGTH_LONG).show()
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "text/plain")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(intent)
            } catch (e: Exception) {
                scope.launch {
                    Toast.makeText(context, "ファイルを開けませんでした: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        } ?: run {
            scope.launch {
                Toast.makeText(context, "保存に失敗しました", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "API通信履歴",
                subtitle = "全リクエスト・レスポンスを記録",
                onBack = onBack
            )
        },
        floatingActionButton = {
            if (entries.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showExportDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(20.dp),
                    icon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                    text = { Text("ファイル書き出し", fontWeight = FontWeight.Bold) }
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (entries.isEmpty()) {
                Text(
                    "通信履歴はまだありません。\nAI問題生成などを実行するとここに記録されます。",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 40.dp)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = { ApiCommunicationLog.clear(); selectedEntry = null },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("クリア", fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.width(1.dp))
                    Text(
                        text = "${entries.size} 件記録中",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(entries, key = { it.timestamp.toString() + it.url }) { entry ->
                        val isSelected = selectedEntry == entry
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedEntry = if (isSelected) null else entry },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .background(providerColor(entry.provider).copy(alpha = 0.12f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = entry.provider.take(1),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = providerColor(entry.provider)
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "${entry.method} ${entry.statusCode?.toString() ?: "-"}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "${entry.displayTime}  ${entry.durationMs?.let { "${it}ms" } ?: ""}".trimEnd(),
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (entry.responseBody?.isNotBlank() == true) {
                                        IconButton(onClick = { copyToClipboard("レスポンス ${entry.timestamp}", entry.responseBody); Unit }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }

                                Text(
                                    text = entry.url,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (entry.error?.isNotBlank() == true) {
                                    Text(
                                        text = "エラー: ${entry.error}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                            .padding(8.dp)
                                    )
                                }

                                if (isSelected && entry.hasBody) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                    if (entry.requestBody?.isNotBlank() == true) {
                                        Text("リクエストボディ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        SelectionContainer {
                                            Text(
                                                text = entry.requestBody,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                                                    .padding(10.dp)
                                            )
                                        }
                                        IconButton(onClick = { copyToClipboard("リクエスト ${entry.timestamp}", entry.requestBody); Unit }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                        }
                                    }
                                    if (entry.responseBody?.isNotBlank() == true) {
                                        Text("レスポンスボディ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        SelectionContainer {
                                            Text(
                                                text = entry.responseBody,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                                                    .padding(10.dp)
                                            )
                                        }
                                        IconButton(onClick = { copyToClipboard("レスポンス ${entry.timestamp}", entry.responseBody); Unit }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("通信履歴をファイルに書き出し") },
            text = { Text("全エントリをテキストファイルとして保存し、ファイルビューアで開きます。") },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false; exportToFile() }) {
                    Text("書き出し")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("キャンセル") }
            }
        )
    }
}

/** Downloads フォルダーにファイルを作成し、その content URI を返す（スコープドストレージ対応）。 */
private fun insertDownloadsFile(context: Context, fileName: String): android.net.Uri? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
    } else {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        dir?.mkdirs()
        val file = java.io.File(dir, fileName)
        Uri.fromFile(file)
    }
}

@Composable
private fun providerColor(provider: String): Color = when (provider) {
    "OpenAI" -> Color(0xFF6C63FF)
    "Anthropic" -> Color(0xFF00C4CC)
    "Gemini" -> Color(0xFF4285F4)
    else -> MaterialTheme.colorScheme.primary
}
