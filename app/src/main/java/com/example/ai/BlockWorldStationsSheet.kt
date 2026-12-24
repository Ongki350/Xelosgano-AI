package com.example.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Restaurant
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

private data class QuickCraftRecipe(
    val id: String,
    val label: String,
    val desc: String,
    val requiresTable: Boolean,
    val ingredients: Map<String, Int>
)

private val QUICK_RECIPES = listOf(
    QuickCraftRecipe("planks", "Planks (x4)", "1 wood", false, mapOf("wood" to 1)),
    QuickCraftRecipe("stick", "Stick (x4)", "1 wood", false, mapOf("wood" to 1)),
    QuickCraftRecipe("crafting_table", "Crafting Table", "4 wood", false, mapOf("wood" to 4)),
    QuickCraftRecipe("chest", "Chest", "4 wood", false, mapOf("wood" to 4)),
    QuickCraftRecipe("bread", "Bread (+5)", "1 wood + 1 grass", false, mapOf("wood" to 1, "grass" to 1)),
    QuickCraftRecipe("furnace", "Furnace", "8 stone", true, mapOf("stone" to 8)),
    QuickCraftRecipe("wooden_pickaxe", "Wooden Pickaxe", "2 wood + 1 stick", true, mapOf("wood" to 2, "stick" to 1)),
    QuickCraftRecipe("stone_pickaxe", "Stone Pickaxe", "3 stone + 2 stick", true, mapOf("stone" to 3, "stick" to 2)),
    QuickCraftRecipe("iron_pickaxe", "Iron Pickaxe", "5 iron_ore + 2 stick", true, mapOf("iron_ore" to 5, "stick" to 2))
)

private val PALETTE_ITEMS = listOf("wood", "stone", "stick", "iron_ore", "coal_ore", "grass", "dirt")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CraftingTableBottomSheet(
    nearTable: Boolean,
    inventory: Map<String, Int>,
    feedback: String?,
    onDismiss: () -> Unit,
    onCraftFromGrid: (String) -> Unit,
    onCraftQuickRecipe: (String) -> Unit
) {
    val gridSize = if (nearTable) 3 else 2
    val cellCount = gridSize * gridSize
    val slots = remember(gridSize) {
        mutableStateListOf<String?>().apply {
            repeat(cellCount) { add(null) }
        }
    }
    var selectedMaterial by remember { mutableStateOf("wood") }
    var lastDraggedSlot by remember { mutableStateOf(-1) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun placeItemInSlot(index: Int) {
        if (index !in slots.indices) return
        slots[index] = if (slots[index] == selectedMaterial) null else selectedMaterial
    }

    fun buildGridCountsJson(): String {
        val counts = mutableMapOf<String, Int>()
        for (item in slots) {
            if (!item.isNullOrBlank()) {
                counts[item] = (counts[item] ?: 0) + 1
            }
        }
        return JSONObject().apply {
            counts.forEach { (k, v) -> put(k, v) }
        }.toString()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0D1426),
        contentColor = Color.White,
        modifier = Modifier.testTag("crafting_table_sheet")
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
                        imageVector = Icons.Default.Build,
                        contentDescription = null,
                        tint = CyberNeonAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (nearTable) "Crafting Table (3×3)" else "Inventory Crafting (2×2)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (nearTable) "Tap atau geser slot untuk menaruh bahan" else "Dekati crafting_table (< 2 blok) untuk resep 3×3",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_crafting_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Crafting",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                Surface(
                    color = CyberCardBg,
                    border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = feedback,
                        color = CyberNeonCyan,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            Text(
                text = "Pilih bahan lalu tap/drag pada grid:",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PALETTE_ITEMS.forEach { mat ->
                    val count = inventory[mat] ?: 0
                    val selected = selectedMaterial == mat
                    FilterChip(
                        selected = selected,
                        onClick = { selectedMaterial = mat },
                        label = {
                            Text(
                                text = "$mat ($count)",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberNeonAmber.copy(alpha = 0.25f),
                            selectedLabelColor = CyberNeonAmber,
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("craft_mat_$mat")
                    )
                }
            }

            // Grid (2x2 or 3x3)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(gridSize, selectedMaterial) {
                        detectDragGestures(
                            onDragEnd = { lastDraggedSlot = -1 },
                            onDragCancel = { lastDraggedSlot = -1 }
                        ) { change, _ ->
                            val cellPx = size.width / gridSize.toFloat()
                            val col = (change.position.x / cellPx).toInt().coerceIn(0, gridSize - 1)
                            val row = (change.position.y / (size.height / gridSize.toFloat())).toInt().coerceIn(0, gridSize - 1)
                            val idx = row * gridSize + col
                            if (idx != lastDraggedSlot) {
                                lastDraggedSlot = idx
                                slots[idx] = selectedMaterial
                            }
                        }
                    }
            ) {
                for (r in 0 until gridSize) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0 until gridSize) {
                            val idx = r * gridSize + c
                            val item = slots[idx]
                            Surface(
                                color = if (item != null) Color(0xFF1D2C49) else CyberCardBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (item != null) CyberNeonAmber else CyberBorderCyan.copy(alpha = 0.4f)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { placeItemInSlot(idx) }
                                    .testTag("craft_slot_$idx")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = item ?: "+",
                                        color = if (item != null) CyberNeonAmber else Color.White.copy(alpha = 0.3f),
                                        fontSize = if (item != null) 10.sp else 18.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        modifier = Modifier.padding(4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        for (i in slots.indices) slots[i] = null
                    },
                    border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("craft_clear_grid_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "Kosongkan Grid",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bersihkan", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                }

                Button(
                    onClick = { onCraftFromGrid(buildGridCountsJson()) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonAmber,
                        contentColor = CyberDarkBase
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("craft_execute_grid_button")
                ) {
                    Text("Craft dari Grid", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            Text(
                text = "Resep Cepat:",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )

            QUICK_RECIPES.filter { nearTable || !it.requiresTable }.forEach { recipe ->
                Surface(
                    color = CyberCardBg,
                    border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recipe.label,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = recipe.desc,
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Button(
                            onClick = {
                                onCraftQuickRecipe(recipe.id)
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonCyan,
                                contentColor = CyberDarkBase
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("quick_craft_${recipe.id}")
                        ) {
                            Text("Craft", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FurnaceBottomSheet(
    inventory: Map<String, Int>,
    food: FoodInventory,
    stations: StationsState,
    smelting: SmeltingProgress,
    feedback: String?,
    onDismiss: () -> Unit,
    onStartSmelt: (input: String, fuel: String) -> Unit
) {
    var selectedInput by remember { mutableStateOf("iron_ore") }
    var selectedFuel by remember { mutableStateOf("coal_ore") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val outputName = when (selectedInput) {
        "iron_ore" -> "iron_ingot"
        "wood" -> "charcoal"
        "raw_meat" -> "cooked_meat"
        else -> "?"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF1A100C),
        contentColor = Color.White,
        modifier = Modifier.testTag("furnace_sheet")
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
                        imageVector = Icons.Default.LocalFireDepartment,
                        contentDescription = null,
                        tint = Color(0xFFFF8C42),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Furnace (Tungku)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Durability: ${stations.furnaceDurability}/${stations.furnaceMaxDurability} penggunaan",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB27D)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_furnace_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Furnace",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            // Input -> Output visual slots
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FurnaceSlotCard(
                    title = "Input",
                    value = selectedInput,
                    accent = CyberNeonAmber,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = Color(0xFFFF8C42)
                )
                FurnaceSlotCard(
                    title = "Output",
                    value = outputName,
                    accent = CyberNeonGreen,
                    modifier = Modifier.weight(1f)
                )
            }

            Text("Pilih Input:", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val inputOptions = listOf(
                    "iron_ore" to (inventory["iron_ore"] ?: 0),
                    "wood" to (inventory["wood"] ?: 0),
                    "raw_meat" to food.rawMeat
                )
                inputOptions.forEach { (id, count) ->
                    FilterChip(
                        selected = selectedInput == id,
                        onClick = { selectedInput = id },
                        label = { Text("$id ($count)", fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0x33FF8C42),
                            selectedLabelColor = Color(0xFFFFB27D),
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("furnace_input_$id")
                    )
                }
            }

            Text("Pilih Bahan Bakar (Fuel):", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val fuelOptions = listOf(
                    "coal_ore" to (inventory["coal_ore"] ?: 0),
                    "charcoal" to (inventory["charcoal"] ?: 0),
                    "wood" to (inventory["wood"] ?: 0)
                )
                fuelOptions.forEach { (id, count) ->
                    FilterChip(
                        selected = selectedFuel == id,
                        onClick = { selectedFuel = id },
                        label = { Text("$id ($count)", fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0x33FF6B35),
                            selectedLabelColor = Color(0xFFFF9B54),
                            containerColor = CyberCardBg,
                            labelColor = Color.White.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("furnace_fuel_$id")
                    )
                }
            }

            AnimatedVisibility(visible = smelting.active) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Memasak ${smelting.input} → ${smelting.output} (${(smelting.progress * 100).toInt()}%)",
                        color = Color(0xFFFFB27D),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    LinearProgressIndicator(
                        progress = { smelting.progress },
                        color = Color(0xFFFF8C42),
                        trackColor = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                Text(
                    text = feedback,
                    color = CyberNeonCyan,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Button(
                onClick = { onStartSmelt(selectedInput, selectedFuel) },
                enabled = !smelting.active && stations.nearFurnace,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF6B35),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("furnace_start_smelt_button")
            ) {
                Icon(
                    imageVector = Icons.Default.LocalFireDepartment,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (smelting.active) "Sedang Memasak..." else "Mulai Smelt ($selectedInput → $outputName)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FurnaceSlotCard(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CyberCardBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = title, color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
            Text(
                text = value,
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EatFoodBottomSheet(
    survival: SteveSurvivalState,
    onDismiss: () -> Unit,
    onEat: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = listOf(
        Triple("cooked_meat", "Cooked Meat (+6 hunger)", survival.food.cookedMeat),
        Triple("cooked_fish", "Cooked Fish (+6 hunger)", survival.food.cookedFish),
        Triple("bread", "Bread (+5 hunger)", survival.food.bread),
        Triple("apple", "Apple (+4 hunger)", survival.food.apple),
        Triple("carrot", "Carrot (+3 hunger)", survival.food.carrot),
        Triple("potato", "Potato (+2 hunger)", survival.food.potato),
        Triple("raw_fish", "Raw Fish (+2 hunger)", survival.food.rawFish),
        Triple("raw_meat", "Raw Meat (+2 hunger)", survival.food.rawMeat)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E1B16),
        contentColor = Color.White,
        modifier = Modifier.testTag("eat_food_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Restaurant,
                        contentDescription = null,
                        tint = CyberNeonGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Makan (${survival.hunger}/${survival.maxHunger} Hunger)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_food_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Menu Makan",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            options.forEach { (id, label, count) ->
                Surface(
                    color = CyberCardBg,
                    border = BorderStroke(
                        1.dp,
                        if (count > 0) CyberNeonGreen.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(text = "Stok: $count", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                        }
                        Button(
                            onClick = { onEat(id) },
                            enabled = count > 0 && survival.hunger < survival.maxHunger,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonGreen,
                                contentColor = CyberDarkBase
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("eat_button_$id")
                        ) {
                            Text("Makan", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
