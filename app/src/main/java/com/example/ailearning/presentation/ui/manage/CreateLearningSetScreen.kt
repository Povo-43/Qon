package com.example.ailearning.presentation.ui.manage

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import com.example.ailearning.data.local.file.MaterialImageStore
import com.example.ailearning.domain.model.LearningSet
import com.example.ailearning.presentation.ui.components.AppTopBar
import com.example.ailearning.presentation.viewmodel.LearningSetViewModel
import java.io.File

@Composable
fun CreateLearningSetScreen(
    viewModel: LearningSetViewModel,
    learningSet: LearningSet? = null,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val isEdit = learningSet != null
    val initialName = if (isEdit) learningSet!!.name else ""
    val initialSubject = if (isEdit) learningSet!!.subject else ""
    val initialCategory = if (isEdit) learningSet!!.category else ""
    val initialUnit = if (isEdit) learningSet!!.unit else ""
    val initialScope = if (isEdit) learningSet!!.scope else ""
    val initialMaterialText = if (isEdit) learningSet!!.materialText else ""
    val initialImages = if (isEdit) learningSet!!.materialImages else emptyList()
    var name by remember { mutableStateOf(initialName) }
    var subject by remember { mutableStateOf(initialSubject) }
    var category by remember { mutableStateOf(initialCategory) }
    var unit by remember { mutableStateOf(initialUnit) }
    var scope by remember { mutableStateOf(initialScope) }
    var materialText by remember { mutableStateOf(initialMaterialText) }
    var existingImages by remember { mutableStateOf(initialImages) }
    var newImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var isSaving by remember { mutableStateOf(false) }

    val error by viewModel.error.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val canSave = !isSaving && name.isNotBlank() && subject.isNotBlank() &&
        category.isNotBlank() && unit.isNotBlank()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = if (isEdit) "学習セットを編集" else "新しい学習セット",
                onBack = onCancel
            )
        },
        bottomBar = {
            Surface(
                modifier = Modifier.navigationBarsPadding(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 16.dp
            ) {
                Button(
                    onClick = {
                        if (isSaving) return@Button
                        isSaving = true
                        coroutineScope.launch {
                            if (isEdit) {
                                val set = learningSet ?: return@launch
                                val saved = viewModel.updateLearningSet(
                                    set = set,
                                    materialText = materialText,
                                    keptImagePaths = existingImages,
                                    removedImagePaths = initialImages.filter { it !in existingImages },
                                    newImageUris = newImages
                                )
                                if (saved) onSave()
                            } else {
                                val result = viewModel.createLearningSet(
                                    name, subject, category, unit, scope, materialText, newImages
                                )
                                if (result.isSuccess) onSave()
                            }
                            isSaving = false
                        }
                    },
                    enabled = canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            if (isEdit) "内容を更新" else "学習セットを作成",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "AIが問題をつくります",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "学習したい範囲を入力してください。科目・単元の情報をもとに出題します。",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Text(text = "基本情報", fontSize = 15.sp, fontWeight = FontWeight.Bold)

            FormField(
                label = "学習セット名",
                value = name,
                onValueChange = { name = it },
                placeholder = "例: 高校数学 微分積分"
            )
            FormField(
                label = "科目",
                value = subject,
                onValueChange = { subject = it },
                placeholder = "例: 数学"
            )
            FormField(
                label = "カテゴリ",
                value = category,
                onValueChange = { category = it },
                placeholder = "例: 微分法"
            )
            FormField(
                label = "単元",
                value = unit,
                onValueChange = { unit = it },
                placeholder = "例: 接線と導関数"
            )
            FormField(
                label = "範囲（任意）",
                value = scope,
                onValueChange = { scope = it },
                placeholder = "例: 教科書 p.40〜p.58"
            )

            MaterialSection(
                materialText = materialText,
                onMaterialTextChange = { materialText = it },
                existingImages = existingImages,
                newImages = newImages,
                onAddImages = { added ->
                    val remaining = MaterialImageStore.MAX_PROMPT_IMAGES - existingImages.size - newImages.size
                    if (remaining > 0) {
                        newImages = newImages + added.take(remaining)
                    }
                },
                onRemoveExisting = { index ->
                    existingImages = existingImages.filterIndexed { i, _ -> i != index }
                },
                onRemoveNew = { index ->
                    newImages = newImages.filterIndexed { i, _ -> i != index }
                }
            )

            error?.let { msg ->
                Text(text = msg, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

/** 教材（画像 + メモ）セクション */
@Composable
private fun MaterialSection(
    materialText: String,
    onMaterialTextChange: (String) -> Unit,
    existingImages: List<String>,
    newImages: List<Uri>,
    onAddImages: (List<Uri>) -> Unit,
    onRemoveExisting: (Int) -> Unit,
    onRemoveNew: (Int) -> Unit
) {
    val totalCount = existingImages.size + newImages.size
    val atLimit = totalCount >= MaterialImageStore.MAX_PROMPT_IMAGES

    val pickImages = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MaterialImageStore.MAX_PROMPT_IMAGES)
    ) { uris ->
        if (uris.isNotEmpty()) onAddImages(uris)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text = "出題元の教材（任意）", fontSize = 15.sp, fontWeight = FontWeight.Bold)

        Text(
            text = "教材の写真やメモを追加すると、AIがその内容に沿って問題を出題します。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 画像サムネイル行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            existingImages.forEachIndexed { index, path ->
                MaterialImageThumbnail(
                    model = File(path),
                    onRemove = { onRemoveExisting(index) }
                )
            }
            newImages.forEachIndexed { index, uri ->
                MaterialImageThumbnail(
                    model = uri,
                    onRemove = { onRemoveNew(index) }
                )
            }
            if (!atLimit) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            pickImages.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "教材画像を追加",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "追加",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = materialText,
            onValueChange = onMaterialTextChange,
            label = { Text("教材メモ") },
            placeholder = {
                Text(
                    "例: p.40〜45 の定義と例題を出題範囲にする。公式の一覧は画像参照。",
                    fontSize = 14.sp
                )
            },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 10,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun MaterialImageThumbnail(
    model: Any,
    onRemove: () -> Unit
) {
    Box {
        AsyncImage(
            model = model,
            contentDescription = "教材画像",
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(22.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove)
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "削除",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, fontSize = 14.sp) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp)
    )
}
