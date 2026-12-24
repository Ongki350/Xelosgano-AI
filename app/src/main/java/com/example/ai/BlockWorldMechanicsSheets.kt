package com.example.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class BrewingIngredientDef(
    val id: String,
    val label: String,
    val result: String
)

private val BREWING_INGREDIENTS = listOf(
    BrewingIngredientDef("sugar", "Sugar", "Speed (60s)"),
    BrewingIngredientDef("blaze_powder", "Blaze Powder", "Strength (60s)"),
    BrewingIngredientDef("glistering_melon", "Glistering Melon", "Healing (+4 HP)"),
    BrewingIngredientDef("ghast_tear", "Ghast Tear", "Regen (10s)"),
    BrewingIngredientDef("spider_eye", "Spider Eye", "Poison (10s)"),
    BrewingIngredientDef("nether_wart", "Nether Wart", "Regen (10s)")
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrewingStandBottomSheet(
    brewing: BrewingProgress,
    potionStock: Map<String, Int>,
    inventory: Map<String, Int>,
    nearBrewingStand: Boolean,
    feedback: String?,
    onDismiss: () -> Unit,
    onBrew: (ingredient: String) -> Unit,
    onDrinkPotion: (type: String) -> Unit
) {
    var selectedIngredient by remember { mutableStateOf("sugar") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val waterBottles = inventory["water_bottle"] ?: 0
    val ingCount = inventory[selectedIngredient] ?: 0
    val canBrew = !brewing.active && nearBrewingStand && waterBottles > 0 && ingCount > 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF1A0F2E),
        contentColor = Color.White,
        modifier = Modifier.testTag("brewing_stand_sheet")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = Color(0xFFD8B4FE),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Brewing Stand",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Water Bottle: $waterBottles • Durasi brew: 10 detik",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD8B4FE)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_brewing_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Brewing Stand",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                SheetFeedbackPill(feedback)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = CyberCardBg,
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Slot Bottle", fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f))
                        Text(
                            "water_bottle ($waterBottles)",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7DD3FC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = CyberCardBg,
                    border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Slot Bahan", fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f))
                        Text(
                            "$selectedIngredient ($ingCount)",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE9D5FF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Text("Pilih Bahan Potion:", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BREWING_INGREDIENTS.forEach { item ->
                    val qty = inventory[item.id] ?: 0
                    FilterChip(
                        selected = selectedIngredient == item.id,
                        onClick = { selectedIngredient = item.id },
                        label = {
                            Text(
                                "${item.label} ($qty) → ${item.result}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF6B21A8),
                            selectedLabelColor = Color(0xFFF3E8FF),
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("brew_ing_${item.id}")
                    )
                }
            }

            AnimatedVisibility(visible = brewing.active) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Meracik ${brewing.ingredient} → ${brewing.output} (${(brewing.progress * 100).toInt()}%)",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFFD8B4FE)
                    )
                    LinearProgressIndicator(
                        progress = { brewing.progress },
                        color = Color(0xFFA855F7),
                        trackColor = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                }
            }

            Button(
                onClick = { onBrew(selectedIngredient) },
                enabled = canBrew,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFA855F7),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("brew_submit_button")
            ) {
                Icon(imageVector = Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        brewing.active -> "Sedang Meracik..."
                        !nearBrewingStand -> "Dekati Brewing Stand (< 2.8 blok)"
                        else -> "Brew"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            Text("Minum Potion Tersedia:", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("healing", "speed", "strength", "regeneration", "poison").forEach { type ->
                    val count = potionStock[type] ?: 0
                    OutlinedButton(
                        onClick = { onDrinkPotion(type) },
                        enabled = count > 0,
                        border = BorderStroke(
                            1.dp,
                            if (count > 0) Color(0xFFD8B4FE).copy(alpha = 0.75f) else Color.White.copy(alpha = 0.2f)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("drink_potion_$type")
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalDrink,
                            contentDescription = "Minum $type potion",
                            tint = if (count > 0) Color(0xFFD8B4FE) else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${type.replaceFirstChar { it.uppercase() }} ($count)",
                            color = if (count > 0) Color(0xFFF3E8FF) else Color.White.copy(alpha = 0.4f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FarmingBottomSheet(
    seeds: SeedsState,
    crops: List<CropState>,
    nearFarmland: Boolean,
    boneMealCount: Int,
    feedback: String?,
    onDismiss: () -> Unit,
    onTillSoil: () -> Unit,
    onPlant: (cropType: String) -> Unit,
    onHarvest: () -> Unit,
    onBoneMeal: () -> Unit
) {
    var selectedSeed by remember { mutableStateOf("wheat") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E1D12),
        contentColor = Color.White,
        modifier = Modifier.testTag("farming_sheet")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Eco,
                        contentDescription = null,
                        tint = Color(0xFFA3E635),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Farming & Kebun",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Farmland dekat: ${if (nearFarmland) "YA" else "TIDAK"} • Bone Meal: $boneMealCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFBEF264)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_farming_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Menu Farming",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                SheetFeedbackPill(feedback)
            }

            Text("Slot Seeds (Bibit):", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "wheat" to seeds.wheat,
                    "carrot" to seeds.carrot,
                    "potato" to seeds.potato
                ).forEach { (id, qty) ->
                    FilterChip(
                        selected = selectedSeed == id,
                        onClick = { selectedSeed = id },
                        label = { Text("${id}_seeds ($qty)", fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF3F6212),
                            selectedLabelColor = Color(0xFFECFCCB),
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("farm_seed_$id")
                    )
                }
            }

            // Action Buttons: Till, Plant, Harvest, Bone Meal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onTillSoil,
                    border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.75f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("farm_till_button")
                ) {
                    Text("Till Soil", color = Color(0xFFFCD34D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onPlant(selectedSeed) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF84CC16),
                        contentColor = CyberDarkBase
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("farm_plant_button")
                ) {
                    Text("Plant", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onHarvest,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonAmber,
                        contentColor = CyberDarkBase
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("farm_harvest_button")
                ) {
                    Text("Harvest", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onBoneMeal,
                    enabled = boneMealCount > 0,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.75f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("farm_bonemeal_button")
                ) {
                    Text("Bone Meal ($boneMealCount)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Text("Tanaman Aktif (${crops.size}):", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            if (crops.isEmpty()) {
                Text(
                    "Belum ada tanaman. Olah tanah lalu tekan Plant.",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp
                )
            } else {
                crops.forEach { c ->
                    Surface(
                        color = CyberCardBg,
                        border = BorderStroke(
                            1.dp,
                            if (c.mature) CyberNeonAmber else Color(0xFF84CC16).copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${c.type} (${c.x},${c.y},${c.z})",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (c.mature) "MATANG 4/4" else "Tahap ${c.stage}/4",
                                    color = if (c.mature) CyberNeonAmber else Color(0xFFBEF264),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            LinearProgressIndicator(
                                progress = { c.ratio },
                                color = if (c.mature) CyberNeonAmber else Color(0xFF84CC16),
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(99.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RedstoneBottomSheet(
    redstone: RedstoneSummary,
    inventory: Map<String, Int>,
    feedback: String?,
    onDismiss: () -> Unit,
    onToggleView: () -> Unit,
    onPlaceBlock: (type: String) -> Unit,
    onToggleLever: () -> Unit,
    onBuildPistonDoor: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF220A0E),
        contentColor = Color.White,
        modifier = Modifier.testTag("redstone_sheet")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = Color(0xFFFF4D4D),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Redstone & Sirkuit",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Wires: ${redstone.wires} • Pistons: ${redstone.pistons} • Levers: ${redstone.levers} • ON: ${redstone.poweredCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF9B9B)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_redstone_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Menu Redstone",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                SheetFeedbackPill(feedback)
            }

            Button(
                onClick = onToggleView,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (redstone.viewMode) Color(0xFFDC2626) else Color(0xFF334155),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("redstone_view_toggle_button")
            ) {
                Icon(imageVector = Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (redstone.viewMode) "Redstone View: ON (Merah/Abu)" else "Redstone View: OFF",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onPlaceBlock("redstone_wire") },
                    border = BorderStroke(1.dp, Color(0xFFFF4D4D).copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("redstone_place_wire_button")
                ) {
                    Text(
                        "Place Wire (${(inventory["redstone_wire"] ?: 0) + (inventory["redstone_dust"] ?: 0)})",
                        color = Color(0xFFFFA5A5),
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { onPlaceBlock("lever") },
                    border = BorderStroke(1.dp, Color(0xFF94A3B8).copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("redstone_place_lever_button")
                ) {
                    Text(
                        "Place Lever (${inventory["lever"] ?: 0})",
                        color = Color.White,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { onPlaceBlock("piston") },
                    border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("redstone_place_piston_button")
                ) {
                    Text(
                        "Place Piston (${inventory["piston"] ?: 0})",
                        color = CyberNeonAmber,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleLever,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFEF4444),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("redstone_toggle_lever_button")
                ) {
                    Icon(imageVector = Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Toggle Lever", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onBuildPistonDoor,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonCyan,
                        contentColor = CyberDarkBase
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("redstone_build_door_button")
                ) {
                    Text("Piston Door", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SheetFeedbackPill(text: String) {
    Surface(
        color = CyberCardBg,
        border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            color = CyberNeonCyan,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}
