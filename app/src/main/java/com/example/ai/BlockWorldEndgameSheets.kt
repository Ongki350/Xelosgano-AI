package com.example.ai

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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.mutableIntStateOf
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

private data class EnchantOptionDef(
    val name: String,
    val maxLevel: Int,
    val defaultTarget: String,
    val desc: String
)

private val ENCHANT_OPTIONS = listOf(
    EnchantOptionDef("Efficiency", 5, "pickaxe", "Kecepatan tambang +20%/level"),
    EnchantOptionDef("Unbreaking", 3, "pickaxe", "Durability +50%/level"),
    EnchantOptionDef("Sharpness", 5, "sword", "Damage serangan +1/level"),
    EnchantOptionDef("Protection", 4, "armor", "Defense armor +1/level")
)

private data class ArmorSlotSpec(
    val id: String,
    val label: String,
    val cost: Int
)

private val ARMOR_SLOT_SPECS = listOf(
    ArmorSlotSpec("helmet", "Helmet", 5),
    ArmorSlotSpec("chestplate", "Chestplate", 8),
    ArmorSlotSpec("leggings", "Leggings", 7),
    ArmorSlotSpec("boots", "Boots", 4)
)

private val ARMOR_MATERIAL_OPTIONS = listOf("leather", "iron", "diamond")

private fun armorDefenseValue(material: String, slot: String): Int = when (material) {
    "leather" -> when (slot) {
        "helmet" -> 1
        "chestplate" -> 3
        "leggings" -> 2
        else -> 1
    }
    "iron" -> when (slot) {
        "helmet" -> 3
        "chestplate" -> 6
        "leggings" -> 5
        else -> 3
    }
    "diamond" -> when (slot) {
        "helmet" -> 6
        "chestplate" -> 10
        "leggings" -> 8
        else -> 6
    }
    else -> 0
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ArmorPanelBottomSheet(
    armor: ArmorState,
    nearCraftingTable: Boolean,
    inventory: Map<String, Int>,
    feedback: String?,
    onDismiss: () -> Unit,
    onCraftArmor: (slot: String, material: String) -> Unit,
    onEquipArmor: (slot: String, armorName: String) -> Unit
) {
    var selectedMaterial by remember { mutableStateOf("iron") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val matInvKey = if (selectedMaterial == "iron") "iron_ingot" else selectedMaterial
    val matCount = inventory[matInvKey] ?: 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E1629),
        contentColor = Color.White,
        modifier = Modifier.testTag("armor_panel_sheet")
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
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = CyberNeonCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Armor & Defense (${armor.defense} DEF)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (nearCraftingTable) {
                                "Siap craft armor di crafting_table"
                            } else {
                                "Dekati crafting_table (< 2 blok) untuk craft armor baru"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_armor_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Panel Armor",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                FeedbackBanner(feedback)
            }

            Text(
                text = "Pilih Material Craft ($matInvKey tersedia: $matCount):",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ARMOR_MATERIAL_OPTIONS.forEach { mat ->
                    val invKey = if (mat == "iron") "iron_ingot" else mat
                    val qty = inventory[invKey] ?: 0
                    val accent = when (mat) {
                        "diamond" -> CyberNeonCyan
                        "iron" -> Color(0xFFDDE6F2)
                        else -> Color(0xFFD89A6A)
                    }
                    FilterChip(
                        selected = selectedMaterial == mat,
                        onClick = { selectedMaterial = mat },
                        label = {
                            Text(
                                text = "${mat.replaceFirstChar { it.uppercase() }} ($qty)",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = accent,
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("armor_mat_$mat")
                    )
                }
            }

            ARMOR_SLOT_SPECS.forEach { spec ->
                val equipped = armor.slotItem(spec.id)
                val dur = armor.slotDurability(spec.id).coerceIn(0, 100)
                val durRatio = dur / 100f
                val armorKey = "${selectedMaterial}_${spec.id}"
                val inInv = inventory[armorKey] ?: 0
                val defVal = armorDefenseValue(selectedMaterial, spec.id)

                Surface(
                    color = CyberCardBg,
                    border = BorderStroke(
                        1.dp,
                        if (equipped.isNotBlank()) CyberNeonCyan.copy(alpha = 0.55f) else CyberBorderCyan.copy(alpha = 0.28f)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${spec.label}: ${if (equipped.isBlank()) "Kosong" else equipped}",
                                    color = if (equipped.isNotBlank()) CyberNeonCyan else Color.White.copy(alpha = 0.85f),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Biaya: ${spec.cost} $matInvKey (+$defVal DEF) • Stok: $inInv",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(
                                text = "$dur/100",
                                color = when {
                                    equipped.isBlank() -> Color.White.copy(alpha = 0.4f)
                                    dur > 50 -> CyberNeonGreen
                                    dur > 20 -> CyberNeonAmber
                                    else -> CyberNeonMagenta
                                },
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        LinearProgressIndicator(
                            progress = { if (equipped.isBlank()) 0f else durRatio },
                            color = when {
                                dur > 50 -> CyberNeonGreen
                                dur > 20 -> CyberNeonAmber
                                else -> CyberNeonMagenta
                            },
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onCraftArmor(spec.id, selectedMaterial) },
                                enabled = nearCraftingTable && matCount >= spec.cost,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyberNeonAmber,
                                    contentColor = CyberDarkBase
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("craft_armor_${spec.id}")
                            ) {
                                Text("Craft ${selectedMaterial.take(1).uppercase()}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onEquipArmor(spec.id, armorKey) },
                                enabled = inInv > 0 || equipped != armorKey,
                                border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.65f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("equip_armor_${spec.id}")
                            ) {
                                Text("Pakai", color = CyberNeonCyan, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EnchantingTableBottomSheet(
    xpState: XpState,
    enchantments: EnchantmentsState,
    inventory: Map<String, Int>,
    nearEnchantingTable: Boolean,
    feedback: String?,
    onDismiss: () -> Unit,
    onEnchant: (item: String, enchant: String, level: Int) -> Unit
) {
    var selectedItem by remember { mutableStateOf("pickaxe") }
    var selectedEnchant by remember { mutableStateOf(ENCHANT_OPTIONS.first().name) }
    var selectedLevel by remember { mutableIntStateOf(1) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val currentDef = ENCHANT_OPTIONS.firstOrNull { it.name == selectedEnchant } ?: ENCHANT_OPTIONS.first()
    val safeLevel = selectedLevel.coerceIn(1, currentDef.maxLevel)
    val xpCost = safeLevel * 2
    val lapisCost = safeLevel
    val lapisOwned = inventory["lapis_lazuli"] ?: 0
    val canEnchant = nearEnchantingTable && xpState.xp >= xpCost && lapisOwned >= lapisCost

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF150E26),
        contentColor = Color.White,
        modifier = Modifier.testTag("enchanting_table_sheet")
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
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFFD0A9FF),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Enchanting Table",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "XP: ${xpState.xp} (Lv.${xpState.level}) • Lapis Lazuli: $lapisOwned",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD0A9FF)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_enchant_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Enchanting Table",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                FeedbackBanner(feedback)
            }

            Text("1. Pilih Item:", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("pickaxe" to "Pickaxe", "sword" to "Sword", "armor" to "Armor").forEach { (id, label) ->
                    FilterChip(
                        selected = selectedItem == id,
                        onClick = { selectedItem = id },
                        label = { Text(label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberNeonPurple.copy(alpha = 0.35f),
                            selectedLabelColor = Color(0xFFE3C8FF),
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("enchant_item_$id")
                    )
                }
            }

            Text("2. Pilih Enchantment:", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ENCHANT_OPTIONS.forEach { def ->
                    FilterChip(
                        selected = selectedEnchant == def.name,
                        onClick = {
                            selectedEnchant = def.name
                            selectedItem = def.defaultTarget
                            selectedLevel = selectedLevel.coerceIn(1, def.maxLevel)
                        },
                        label = { Text(def.name, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF4C2A85),
                            selectedLabelColor = Color(0xFFEDE0FF),
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("enchant_type_${def.name.lowercase()}")
                    )
                }
            }
            Text(
                text = currentDef.desc,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )

            Text("3. Pilih Level (1–${currentDef.maxLevel}):", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (lvl in 1..currentDef.maxLevel) {
                    FilterChip(
                        selected = safeLevel == lvl,
                        onClick = { selectedLevel = lvl },
                        label = { Text("Lv.$lvl", fontSize = 12.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberNeonCyan.copy(alpha = 0.25f),
                            selectedLabelColor = CyberNeonCyan,
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("enchant_level_$lvl")
                    )
                }
            }

            // Cost Summary Card
            Surface(
                color = CyberCardBg,
                border = BorderStroke(1.dp, Color(0xFFD0A9FF).copy(alpha = 0.45f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Biaya: $xpCost XP + $lapisCost Lapis Lazuli",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (canEnchant) CyberNeonGreen else Color(0xFFFFB3C1)
                    )
                    Text(
                        text = "$selectedEnchant $safeLevel",
                        fontSize = 12.sp,
                        color = Color(0xFFD0A9FF),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!enchantments.isEmpty) {
                Text(
                    text = "Enchant Aktif:",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    enchantments.allLabels().forEach { label ->
                        Surface(
                            color = CyberNeonPurple.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Color(0xFFD0A9FF).copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = label,
                                color = Color(0xFFEDE0FF),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { onEnchant(selectedItem, selectedEnchant, safeLevel) },
                enabled = canEnchant,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF9C6BFF),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("enchant_submit_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (!nearEnchantingTable) {
                        "Dekati Enchanting Table (< 2.5 blok)"
                    } else {
                        "Enchant $selectedItem ($selectedEnchant $safeLevel)"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VillagerTradeBottomSheet(
    villagerName: String,
    nearVillager: Boolean,
    trades: List<VillagerTradeItem>,
    inventory: Map<String, Int>,
    feedback: String?,
    onDismiss: () -> Unit,
    onTrade: (tradeIndex: Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val emeralds = inventory["emerald"] ?: 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E1D1B),
        contentColor = Color.White,
        modifier = Modifier.testTag("villager_trade_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = Icons.Default.Storefront,
                        contentDescription = null,
                        tint = CyberNeonGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = villagerName.ifBlank { "Villager Trader" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Emerald: $emeralds • Setiap trade memberi +2 XP",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyberNeonGreen
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_trade_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Menu Trade",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                FeedbackBanner(feedback)
            }

            trades.forEachIndexed { index, trade ->
                val owned = inventory[trade.inputItem] ?: 0
                val affordable = nearVillager && owned >= trade.inputQty
                Surface(
                    color = CyberCardBg,
                    border = BorderStroke(
                        1.dp,
                        if (affordable) CyberNeonGreen.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = trade.label,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Punya: $owned ${trade.inputItem}",
                                color = if (owned >= trade.inputQty) CyberNeonGreen else Color.White.copy(alpha = 0.58f),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Button(
                            onClick = { onTrade(index) },
                            enabled = affordable,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonGreen,
                                contentColor = CyberDarkBase
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("trade_button_$index")
                        ) {
                            Text("Trade", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BossFightBottomSheet(
    boss: BossState,
    survival: SteveSurvivalState,
    armor: ArmorState,
    feedback: String?,
    onDismiss: () -> Unit,
    onSpawnBoss: () -> Unit,
    onAttack: () -> Unit,
    onDodge: () -> Unit,
    onHeal: () -> Unit,
    onAutoFight: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF210A14),
        contentColor = Color.White,
        modifier = Modifier.testTag("boss_fight_sheet")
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
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFFFF3D6E),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Boss Fight: ${boss.name}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (boss.active) {
                                "Fase ${boss.phase} • Kemenangan: ${boss.defeatedCount}"
                            } else {
                                "Belum aktif • Kemenangan: ${boss.defeatedCount}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF8FA8)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_boss_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Boss Fight",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            // Big Red Boss HP Bar
            Surface(
                color = Color(0x99380D1B),
                border = BorderStroke(1.dp, Color(0xFFFF3D6E).copy(alpha = 0.8f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${boss.name} (Fase ${boss.phase})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFFFFB3C1)
                        )
                        Text(
                            text = "${boss.hp}/${boss.maxHp} HP",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFFFF3D6E)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { if (boss.active) boss.ratio else 0f },
                        color = Color(0xFFFF2A5F),
                        trackColor = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                    if (boss.fireballNote.isNotBlank()) {
                        Text(
                            text = boss.fireballNote,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = CyberNeonAmber
                        )
                    }
                }
            }

            // Steve Combat Summary
            Text(
                text = "Steve HP ${survival.health}/${survival.maxHealth} • Hunger ${survival.hunger}/${survival.maxHunger} • DEF ${armor.defense}",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = CyberNeonCyan
            )
            Text(
                text = "Hadiah mengalahkan boss: +5 diamond, +6 emerald, +1 ender_dragon_egg, +50 XP",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.72f)
            )

            if (!feedback.isNullOrBlank()) {
                FeedbackBanner(feedback)
            }

            if (!boss.active) {
                Button(
                    onClick = onSpawnBoss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF2A5F),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("boss_spawn_button")
                ) {
                    Icon(imageVector = Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Spawn Ender Dragon", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onAttack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF2A5F),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("boss_attack_button")
                    ) {
                        Icon(imageVector = Icons.Default.Bolt, contentDescription = "Serang Boss", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Attack", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onDodge,
                        border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.75f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("boss_dodge_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsRun,
                            contentDescription = "Hindari Serangan",
                            tint = CyberNeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Dodge", color = CyberNeonCyan, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onHeal,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberNeonGreen,
                            contentColor = CyberDarkBase
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("boss_heal_button")
                    ) {
                        Icon(imageVector = Icons.Default.Favorite, contentDescription = "Heal Steve", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Heal", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = onAutoFight,
                    border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.8f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("boss_auto_fight_button")
                ) {
                    Text(
                        text = "Auto Fight Boss (Attack / Dodge / Heal)",
                        color = CyberNeonAmber,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedbackBanner(text: String) {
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
