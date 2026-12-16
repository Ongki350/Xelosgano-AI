package com.example.ai.gamestudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.CyberBorderCyan
import com.example.ai.CyberBorderMagenta
import com.example.ai.CyberCardBg
import com.example.ai.CyberDarkBase
import com.example.ai.CyberNeonAmber
import com.example.ai.CyberNeonCyan
import com.example.ai.CyberNeonGreen
import com.example.ai.CyberNeonMagenta
import com.example.ai.CyberNeonPurple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePorterTab(
    projectName: String,
    onProjectNameChange: (String) -> Unit,
    useCloudAi: Boolean,
    onUseCloudAiChange: (Boolean) -> Unit,
    isLocalModelReady: Boolean,
    isCloudKeyReady: Boolean,
    onTemplateSaved: (primaryFileName: String) -> Unit,
    onOpenEditorTab: () -> Unit,
    onPreviewGame: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var pcCode by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf(GamePorterHelper.PLATFORM_HTML5_CANVAS) }
    var platformDropdownExpanded by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf("") }
    var analysisOutput by remember { mutableStateOf<String?>(null) }
    var templateSummary by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val checklistItems = remember(selectedPlatform) {
        GamePorterHelper.generatePortingChecklist(selectedPlatform)
    }
    val checkedStates = remember { mutableStateMapOf<String, Boolean>() }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyberNeonCyan,
        unfocusedBorderColor = CyberBorderCyan,
        focusedLabelColor = CyberNeonCyan,
        unfocusedLabelColor = Color.White.copy(alpha = 0.72f),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        cursorColor = CyberNeonCyan
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("porter_tab_scroll_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Header & Proyek / Mesin AI
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "AI Game Porter Assistant",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = CyberNeonCyan
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CyberNeonAmber.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = CyberNeonAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Asisten ini menganalisis & mengonversi kode logika PC (GDScript/C#/Python) ke template HTML5/JS atau Godot Mobile. File .exe tidak dapat diubah langsung menjadi .apk; gunakan Godot Export atau Cordova untuk build akhir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = projectName,
                        onValueChange = onProjectNameChange,
                        label = { Text("Nama Proyek Target") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("porter_project_name_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = !useCloudAi,
                            onClick = { onUseCloudAiChange(false) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Memory,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (isLocalModelReady) "AI Lokal (Siap)" else "AI Lokal (Offline)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberNeonCyan.copy(alpha = 0.2f),
                                selectedLabelColor = CyberNeonCyan,
                                selectedLeadingIconColor = CyberNeonCyan,
                                labelColor = Color.White.copy(alpha = 0.82f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("porter_engine_local_chip")
                        )

                        FilterChip(
                            selected = useCloudAi,
                            onClick = { onUseCloudAiChange(true) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Cloud,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (isCloudKeyReady) "Cloud (Siap)" else "Cloud (Perlu Key)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberNeonMagenta.copy(alpha = 0.2f),
                                selectedLabelColor = CyberNeonMagenta,
                                selectedLeadingIconColor = CyberNeonMagenta,
                                labelColor = Color.White.copy(alpha = 0.82f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("porter_engine_cloud_chip")
                        )
                    }
                }
            }
        }

        // 2. Input Kode PC, Dropdown Target Platform, & Tombol Aksi
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderMagenta)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Kode Sumber PC & Target Android",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = CyberNeonMagenta
                    )

                    ExposedDropdownMenuBox(
                        expanded = platformDropdownExpanded,
                        onExpandedChange = { platformDropdownExpanded = !platformDropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedPlatform,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Target Platform Android") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = platformDropdownExpanded)
                            },
                            colors = fieldColors,
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("porter_target_platform_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = platformDropdownExpanded,
                            onDismissRequest = { platformDropdownExpanded = false }
                        ) {
                            GamePorterHelper.TARGET_PLATFORMS.forEach { platform ->
                                DropdownMenuItem(
                                    text = { Text(platform) },
                                    onClick = {
                                        selectedPlatform = platform
                                        platformDropdownExpanded = false
                                    },
                                    modifier = Modifier.testTag(
                                        "porter_platform_option_${platform.replace("/", "_").replace(" ", "_")}"
                                    )
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pcCode,
                        onValueChange = { pcCode = it },
                        label = { Text("Tempel Kode Game PC (GDScript / C# / Python)") },
                        placeholder = {
                            Text(
                                text = "Contoh GDScript/C#/Python:\nextends CharacterBody2D\nvar speed = 250\nfunc _physics_process(delta):\n    if Input.is_action_pressed(\"ui_right\"): ...",
                                color = Color.White.copy(alpha = 0.42f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        },
                        minLines = 6,
                        maxLines = 12,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        ),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("porter_pc_code_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (pcCode.isBlank()) {
                                    errorMessage = "Tempelkan kode game PC terlebih dahulu untuk dianalisis."
                                    return@Button
                                }
                                isBusy = true
                                busyMessage = "AI sedang menganalisis kode PC untuk $selectedPlatform..."
                                errorMessage = null
                                coroutineScope.launch {
                                    try {
                                        val result = GamePorterHelper.analyzePcCodeWithAi(
                                            context = context,
                                            pcCode = pcCode,
                                            targetPlatform = selectedPlatform,
                                            useCloudAi = useCloudAi
                                        )
                                        analysisOutput = result
                                    } catch (t: Throwable) {
                                        errorMessage = t.localizedMessage ?: t.message ?: "Gagal menganalisis kode dengan AI."
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonCyan,
                                contentColor = CyberDarkBase
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("porter_analyze_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Analisis Kode", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        Button(
                            onClick = {
                                if (pcCode.isBlank()) {
                                    errorMessage = "Tempelkan kode game PC terlebih dahulu untuk membuat template."
                                    return@Button
                                }
                                isBusy = true
                                busyMessage = "AI sedang membuat template $selectedPlatform..."
                                errorMessage = null
                                templateSummary = null
                                coroutineScope.launch {
                                    try {
                                        val saved = GamePorterHelper.convertToAndroidTemplateWithAi(
                                            context = context,
                                            pcCode = pcCode,
                                            projectName = projectName,
                                            targetPlatform = selectedPlatform,
                                            useCloudAi = useCloudAi
                                        )
                                        templateSummary = saved.summaryText
                                        onTemplateSaved(saved.primaryFileName)
                                    } catch (t: Throwable) {
                                        errorMessage = t.localizedMessage ?: t.message ?: "Gagal membuat template Android."
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonMagenta,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("porter_convert_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Build,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buat Template Android", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                analysisOutput = GamePorterHelper.analyzePcCode(pcCode, selectedPlatform)
                            },
                            enabled = !isBusy,
                            border = BorderStroke(1.dp, CyberBorderCyan),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberNeonCyan),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("porter_static_analyze_button")
                        ) {
                            Text("Analisis Cepat (Offline)", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                coroutineScope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        val rawTemplate = GamePorterHelper.convertToAndroidTemplate(
                                            pcCode = pcCode,
                                            projectName = projectName,
                                            targetPlatform = selectedPlatform
                                        )
                                        GamePorterHelper.saveTemplateOutputToProject(
                                            context = context,
                                            projectName = projectName,
                                            targetPlatform = selectedPlatform,
                                            rawTemplateOutput = rawTemplate
                                        )
                                    }
                                    templateSummary = saved.summaryText
                                    onTemplateSaved(saved.primaryFileName)
                                }
                            },
                            enabled = !isBusy,
                            border = BorderStroke(1.dp, CyberBorderMagenta),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberNeonMagenta),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("porter_offline_template_button")
                        ) {
                            Text("Template Dasar (Offline)", fontSize = 12.sp)
                        }
                    }

                    if (isBusy) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = CyberNeonCyan
                            )
                            Text(
                                text = busyMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = CyberNeonCyan
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0x33FF3B5C),
                            border = BorderStroke(1.dp, Color(0x99FF3B5C)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("porter_error_banner")
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFF9DB0),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (!templateSummary.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CyberNeonGreen.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CyberNeonGreen.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("porter_template_saved_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = templateSummary.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyberNeonGreen
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenEditorTab,
                                        border = BorderStroke(1.dp, CyberNeonCyan),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberNeonCyan),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("porter_open_editor_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Code,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Buka di Editor", fontSize = 12.sp)
                                    }
                                    if (selectedPlatform == GamePorterHelper.PLATFORM_HTML5_CANVAS) {
                                        Button(
                                            onClick = onPreviewGame,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = CyberNeonGreen,
                                                contentColor = CyberDarkBase
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("porter_preview_game_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Preview Game", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Hasil Analisis AI
        if (!analysisOutput.isNullOrBlank()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .testTag("porter_analysis_result_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                    border = BorderStroke(1.dp, CyberBorderCyan)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Hasil Analisis Porting ($selectedPlatform)",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = CyberNeonCyan
                        )
                        HorizontalDivider(color = CyberNeonCyan.copy(alpha = 0.25f))
                        Text(
                            text = analysisOutput.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                lineHeight = 20.sp
                            ),
                            color = Color(0xFFE6EDF3)
                        )
                    }
                }
            }
        }

        // 4. Checklist Porting Langkah Demi Langkah
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .testTag("porter_checklist_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberNeonPurple.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            tint = CyberNeonPurple,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Checklist Porting ($selectedPlatform)",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = CyberNeonPurple
                        )
                    }
                    HorizontalDivider(color = CyberNeonPurple.copy(alpha = 0.25f))

                    checklistItems.forEachIndexed { index, task ->
                        val isChecked = checkedStates[task] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { checkedStates[task] = !isChecked }
                                .padding(vertical = 4.dp)
                                .testTag("porter_checklist_item_$index"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checkedStates[task] = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = CyberNeonGreen,
                                    uncheckedColor = CyberNeonCyan.copy(alpha = 0.7f),
                                    checkmarkColor = CyberDarkBase
                                )
                            )
                            Text(
                                text = task,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                color = if (isChecked) {
                                    CyberNeonGreen.copy(alpha = 0.88f)
                                } else {
                                    Color.White.copy(alpha = 0.9f)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
