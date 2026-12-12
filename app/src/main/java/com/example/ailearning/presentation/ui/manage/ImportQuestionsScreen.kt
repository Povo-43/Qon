package com.example.ailearning.presentation.ui.manage

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ailearning.domain.usecase.ImportQuestionsResult
import com.example.ailearning.presentation.ui.components.AppTopBar
import com.example.ailearning.presentation.viewmodel.LearningSetViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun ImportQuestionsScreen(
    viewModel: LearningSetViewModel,
    learningSetId: String,
    onBack: () -> Unit,
    onImportComplete: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isImporting by viewModel.isImporting.collectAsState()
    val importResult by viewModel.importResult.collectAsState()
    val importError by viewModel.importError.collectAsState()

    var text by remember { mutableStateOf("") }
    var showExample by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val promptText = context.getString(com.example.ailearning.R.string.ai_syntax_prompt)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        AppTopBar(
            title = context.getString(com.example.ailearning.R.string.import_questions_title),
            onBack = onBack
        )

        Spacer(modifier = Modifier.height(12.dp))

        // AI に構文を教えるプロンプトをコピー
        Button(
            onClick = {
                clipboard.setPrimaryClip(ClipData.newPlainText("label", promptText))
                copied = true
                CoroutineScope(Dispatchers.Main).launch {
                    kotlinx.coroutines.delay(2500)
                    copied = false
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            androidx.compose.material3.Text(
                text = context.getString(com.example.ailearning.R.string.prompt_copy_button),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (copied) {
            androidx.compose.material3.Text(
                text = context.getString(com.example.ailearning.R.string.prompt_copied),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // テキスト入力エリア
        OutlinedTextField(
            value = text,
            onValueChange = { newValue -> text = newValue },
            label = { androidx.compose.material3.Text(context.getString(com.example.ailearning.R.string.import_questions_hint)) },
            placeholder = {
                androidx.compose.material3.Text(
                    text = context.getString(com.example.ailearning.R.string.import_questions_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
            singleLine = false,
            textStyle = MaterialTheme.typography.bodyMedium,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Text)
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                onClick = { showExample = !showExample },
                modifier = Modifier.align(alignment = Alignment.CenterVertically)
            ) {
                androidx.compose.material3.Text(
                    text = if (showExample) "書式例を隠す" else "書式例を表示",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = {},
                enabled = false,
                modifier = Modifier.align(alignment = Alignment.CenterVertically)
            ) {
                androidx.compose.material3.Text(
                    text = "クリップボードから貼り付け",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }

        if (showExample) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.Text(
                        text = context.getString(com.example.ailearning.R.string.import_questions_example_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.material3.Text(
                        text = context.getString(com.example.ailearning.R.string.import_questions_example),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 20
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 結果表示
        importResult?.let { result ->
            val savedColor = MaterialTheme.colorScheme.primary
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = savedColor.copy(alpha = 0.1f),
                    contentColor = savedColor
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Text(
                            text = context.getString(
                                com.example.ailearning.R.string.import_questions_success,
                                result.saved
                            ),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = savedColor
                        )
                    }
                    if (result.skipped > 0) {
                        androidx.compose.material3.Text(
                            text = context.getString(
                                com.example.ailearning.R.string.import_questions_partial,
                                result.totalParsed,
                                result.saved
                            ),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { onImportComplete() },
                        modifier = Modifier.align(alignment = Alignment.End)
                    ) {
                        androidx.compose.material3.Text(context.getString(com.example.ailearning.R.string.done))
                    }
                }
            }
        }

        // エラー表示
        importError?.let { message ->
            Spacer(modifier = Modifier.height(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    androidx.compose.material3.Text(
                        text = context.getString(com.example.ailearning.R.string.import_questions_parse_error),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    androidx.compose.material3.Text(
                        text = message,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 保存ボタン
        Button(
            onClick = {
                CoroutineScope(Dispatchers.Main).launch {
                    try {
                        viewModel.importQuestionsFromText(learningSetId, text)
                    } catch (e: Exception) {
                        // エラーは importError StateFlow で表示される
                    }
                }
            },
            enabled = text.isNotBlank() && !isImporting,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            if (isImporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                androidx.compose.material3.Text(context.getString(com.example.ailearning.R.string.import_questions_button))
            }
        }

        if (isImporting) {
            androidx.compose.material3.Text(
                text = context.getString(com.example.ailearning.R.string.generating_questions),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
