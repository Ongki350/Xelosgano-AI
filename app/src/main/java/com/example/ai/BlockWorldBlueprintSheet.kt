package com.example.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BP_CATEGORIES = listOf("Semua", "Rumah", "Menara & Benteng", "Pertanian", "Utilitas")
private val BP_ROTATIONS = listOf(0, 90, 180, 270)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BlueprintBuilderBottomSheet(
    blueprints: List<BlueprintMeta>,
    selectedBlueprintName: String,
    onSelectBlueprint: (BlueprintMeta) -> Unit,
    targetX: String,
    targetY: String,
    targetZ: String,
    onTargetXChange: (String) -> Unit,
    onTargetYChange: (String) -> Unit,
    onTargetZChange: (String) -> Unit,
    rotationDeg: Int,
    onRotationChange: (Int) -> Unit,
    inventory: Map<String, Int>,
    stevePosLabel: String,
    isBuilding: Boolean,
    feedback: Pair<Boolean, String>?,
    onUseStevePos: () -> Unit,
    onPickInWorld: () -> Unit,
    onPreview: (BlueprintMeta, Int, Int, Int, Int) -> Unit,
    onBuild: (BlueprintMeta, Int, Int, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember { mutableStateOf("Semua") }

    val filtered = remember(blueprints, selectedCategory) {
        if (selectedCategory == "Semua") blueprints
        else blueprints.filter { it.category == selectedCategory }
    }

    val selected = remember(blueprints, selectedBlueprintName) {
        blueprints.firstOrNull { it.name == selectedBlueprintName } ?: blueprints.firstOrNull()
    }

    val parsedX = targetX.toIntOrNull()
    val parsedY = targetY.toIntOrNull()
    val parsedZ = targetZ.toIntOrNull()
    val coordsValid = parsedX != null && parsedY != null && parsedZ != null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A1020),
        contentColor = Color.White,
        modifier = Modifier.testTag("blueprint_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = CyberNeonCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Architecture,
                            contentDescription = null,
                            tint = CyberNeonCyan,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Blueprint Builder",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "${blueprints.size} struktur siap bangun • offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("blueprint_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Blueprint Builder",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BP_CATEGORIES.forEach { cat ->
                    val active = cat == selectedCategory
                    FilterChip(
                        selected = active,
                        onClick = { selectedCategory = cat },
                        label = {
                            Text(
                                text = cat,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberNeonCyan.copy(alpha = 0.22f),
                            selectedLabelColor = CyberNeonCyan,
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.78f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = active,
                            borderColor = CyberBorderCyan.copy(alpha = 0.35f),
                            selectedBorderColor = CyberNeonCyan.copy(alpha = 0.8f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("blueprint_cat_$cat")
                    )
                }
            }

            // Blueprint Selector Horizontal Carousel
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("blueprint_selector_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filtered.forEach { bp ->
                    val isSelected = selected?.name == bp.name
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) Color(0xFF102A3F) else CyberCardBg,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) CyberNeonCyan else CyberBorderCyan.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .width(156.dp)
                            .heightIn(min = 76.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectBlueprint(bp) }
                            .testTag("blueprint_card_${bp.name}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = bp.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) CyberNeonCyan else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Terpilih",
                                        tint = CyberNeonCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${bp.sizeLabel} • ${bp.totalBlocks} blok",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                ),
                                color = CyberNeonAmber,
                                maxLines = 1
                            )
                            Text(
                                text = bp.category,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.55f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (selected != null) {
                val (rotW, rotD) = selected.rotatedFootprint(rotationDeg)

                // Selected blueprint summary
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0E182B),
                    border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selected.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = CyberNeonCyan
                            )
                            Surface(
                                color = CyberNeonAmber.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "${rotW}×${selected.height}×${rotD} (${rotationDeg}°)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    ),
                                    color = CyberNeonAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = selected.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Target Position Section
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Posisi Target (X, Y, Z)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CoordInputField(
                            value = targetX,
                            onValueChange = onTargetXChange,
                            label = "X (0-63)",
                            tag = "blueprint_input_x",
                            modifier = Modifier.weight(1f)
                        )
                        CoordInputField(
                            value = targetY,
                            onValueChange = onTargetYChange,
                            label = "Y (52-83)",
                            tag = "blueprint_input_y",
                            modifier = Modifier.weight(1f)
                        )
                        CoordInputField(
                            value = targetZ,
                            onValueChange = onTargetZChange,
                            label = "Z (0-63)",
                            tag = "blueprint_input_z",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onUseStevePos,
                            border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("blueprint_use_steve_pos_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = "Gunakan posisi Steve",
                                tint = CyberNeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Steve $stevePosLabel",
                                color = CyberNeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onPickInWorld,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonAmber,
                                contentColor = CyberDarkBase
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("blueprint_pick_in_world_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.TouchApp,
                                contentDescription = "Pilih koordinat di dunia 3D",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pilih di Dunia",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Rotation Selector (0 / 90 / 180 / 270)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RotateRight,
                            contentDescription = null,
                            tint = CyberNeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Rotasi Bangunan",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BP_ROTATIONS.forEach { deg ->
                            val isRotSelected = rotationDeg == deg
                            FilterChip(
                                selected = isRotSelected,
                                onClick = { onRotationChange(deg) },
                                label = {
                                    Text(
                                        text = "$deg°",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberNeonCyan,
                                    selectedLabelColor = CyberDarkBase,
                                    containerColor = CyberCardBg,
                                    labelColor = Color.White.copy(alpha = 0.85f)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isRotSelected,
                                    borderColor = CyberBorderCyan.copy(alpha = 0.45f),
                                    selectedBorderColor = CyberNeonCyan
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("blueprint_rotation_$deg")
                            )
                        }
                    }
                }

                // Material Estimation Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0E1929),
                    border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blueprint_material_estimate_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Estimasi Material",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = CyberNeonAmber
                            )
                            Text(
                                text = "Total ${selected.totalBlocks} blok",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = CyberNeonCyan
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            selected.materials.forEach { item ->
                                val owned = BlockWorldBlueprintRepository.inventoryCountForBlock(inventory, item.blockName)
                                val hasEnough = owned >= item.count
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF142238),
                                    border = BorderStroke(
                                        1.dp,
                                        if (hasEnough) CyberNeonGreen.copy(alpha = 0.55f) else CyberBorderCyan.copy(alpha = 0.3f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(BlockWorldBlueprintRepository.blockColorHex(item.blockName)))
                                        )
                                        Text(
                                            text = "${item.blockName.replace('_', ' ')}: ${item.count}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp
                                            ),
                                            color = Color.White
                                        )
                                        if (owned > 0) {
                                            Text(
                                                text = "($owned)",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 9.sp
                                                ),
                                                color = if (hasEnough) CyberNeonGreen else CyberNeonAmber
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Feedback banner
                if (feedback != null) {
                    val (ok, msg) = feedback
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (ok) CyberNeonGreen.copy(alpha = 0.14f) else CyberNeonMagenta.copy(alpha = 0.16f),
                        border = BorderStroke(
                            1.dp,
                            if (ok) CyberNeonGreen.copy(alpha = 0.65f) else CyberNeonMagenta.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("blueprint_feedback_banner")
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) CyberNeonGreen else Color(0xFFFFB3C1),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.25f))

                // Preview & Build Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (coordsValid) {
                                onPreview(selected, parsedX!!, parsedY!!, parsedZ!!, rotationDeg)
                            }
                        },
                        enabled = coordsValid && !isBuilding,
                        border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.75f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("blueprint_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = "Preview area blueprint",
                            tint = CyberNeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Preview",
                            color = CyberNeonCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Button(
                        onClick = {
                            if (coordsValid) {
                                onBuild(selected, parsedX!!, parsedY!!, parsedZ!!, rotationDeg)
                            }
                        },
                        enabled = coordsValid && !isBuilding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberNeonGreen,
                            contentColor = CyberDarkBase
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("blueprint_build_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Construction,
                            contentDescription = "Bangun Blueprint",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isBuilding) "Membangun..." else "Build",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoordInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val filtered = raw.filter { it.isDigit() || it == '-' }.take(4)
            onValueChange(filtered)
        },
        label = { Text(label, fontSize = 10.sp, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyberNeonCyan,
            unfocusedBorderColor = CyberBorderCyan.copy(alpha = 0.55f),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedLabelColor = CyberNeonCyan,
            unfocusedLabelColor = Color.White.copy(alpha = 0.65f)
        ),
        textStyle = MaterialTheme.typography.bodySmall.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        ),
        modifier = modifier.testTag(tag)
    )
}
