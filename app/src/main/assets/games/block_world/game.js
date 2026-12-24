(function () {
    "use strict";

    // =========================================================================
    // Xelosgano Block World — 64x64x32 Chunked Voxel Engine
    // Biomes: plains, forest, beach, mountain, river
    // Features: Caves + ores, Village + villagers, Zombies, Frustum Culling, LOD
    // =========================================================================

    const WORLD_X = 64;
    const WORLD_Y = 32;
    const WORLD_Z = 64;
    const BASE_Y_OFFSET = 52; // local y=0 -> world y=52, local y=11 -> world y=63 (sea level)
    const SEA_LEVEL_LOCAL = 11;
    const CHUNK_SIZE = 16;
    const CHUNKS_X = WORLD_X / CHUNK_SIZE; // 4
    const CHUNKS_Y = WORLD_Y / CHUNK_SIZE; // 2
    const CHUNKS_Z = WORLD_Z / CHUNK_SIZE; // 4
    const TOTAL_CHUNKS = CHUNKS_X * CHUNKS_Y * CHUNKS_Z; // 32

    // Block IDs (compact Uint8Array: 128KB total!)
    const BID = {
        air: 0,
        grass: 1,
        dirt: 2,
        stone: 3,
        wood: 4,
        leaves: 5,
        sand: 6,
        water: 7,
        snow: 8,
        coal_ore: 9,
        iron_ore: 10,
        diamond_ore: 11,
        dirt_path: 12,
        planks: 13,
        flower: 14,
        crafting_table: 15,
        furnace: 16,
        chest: 17,
        enchanting_table: 18,
        boss_arena: 19,
        portal: 20,
        redstone_wire: 21,
        redstone_torch: 22,
        redstone_repeater: 23,
        piston: 24,
        lever: 25,
        button: 26,
        pressure_plate: 27,
        brewing_stand: 28,
        farmland: 29,
        wheat: 30,
        carrot: 31,
        potato: 32,
        cobblestone: 33,
        mossy_cobblestone: 34,
        stone_bricks: 35,
        smooth_stone: 36,
        cobblestone_slab: 37,
        cobblestone_stairs: 38,
        birch_stairs: 39,
        glass: 40,
        glass_pane: 41,
        door: 42,
        bed: 43,
        torch: 44,
        oak_fence: 45,
        ladder: 46,
        bookshelf: 47,
        composter: 48,
        spruce_trapdoor: 49
    };

    const ID_TO_NAME = {};
    for (const [k, v] of Object.entries(BID)) {
        ID_TO_NAME[v] = k;
    }

    const BLOCK_COLORS = {
        grass: 0x4caf50,
        dirt: 0x8d5524,
        stone: 0x7f8c8d,
        wood: 0x6d4c41,
        leaves: 0x2e7d32,
        sand: 0xe6c27a,
        water: 0x2980b9,
        snow: 0xf1f5f9,
        coal_ore: 0x3b4252,
        iron_ore: 0xb08d72,
        diamond_ore: 0x00e5ff,
        dirt_path: 0xc29b61,
        planks: 0xa16a3d,
        flower: 0xffd54f,
        crafting_table: 0x9c6230,
        furnace: 0x5c6470,
        chest: 0xb8860b,
        enchanting_table: 0x7c3aed,
        boss_arena: 0x2d1b4e,
        portal: 0xa855f7,
        redstone_wire: 0xb91c1c,
        redstone_torch: 0xef4444,
        redstone_repeater: 0x991b1b,
        piston: 0x94a3b8,
        lever: 0x64748b,
        button: 0x78716c,
        pressure_plate: 0x9ca3af,
        brewing_stand: 0xa855f7,
        farmland: 0x5c3a21,
        wheat: 0x84cc16,
        carrot: 0xf97316,
        potato: 0xcab37c,
        cobblestone: 0x8c9299,
        mossy_cobblestone: 0x6f8b67,
        stone_bricks: 0x9aa0a6,
        smooth_stone: 0xb0b5ba,
        cobblestone_slab: 0x81878e,
        cobblestone_stairs: 0x7b8288,
        birch_stairs: 0xd9c79e,
        glass: 0x93d5f0,
        glass_pane: 0xb3e5fc,
        door: 0x6f4321,
        bed: 0xd32f2f,
        torch: 0xffc107,
        oak_fence: 0xb0804f,
        ladder: 0x9e6b3b,
        bookshelf: 0x8b5a2b,
        composter: 0x734b28,
        spruce_trapdoor: 0x5c381f
    };

    const BLOCK_HEX_CSS = {
        grass: "#4caf50",
        dirt: "#8d5524",
        stone: "#7f8c8d",
        wood: "#6d4c41",
        leaves: "#2e7d32",
        sand: "#e6c27a",
        water: "#2980b9",
        snow: "#f1f5f9",
        coal_ore: "#3b4252",
        iron_ore: "#b08d72",
        diamond_ore: "#00e5ff",
        dirt_path: "#c29b61",
        planks: "#a16a3d",
        flower: "#ffd54f",
        crafting_table: "#9c6230",
        furnace: "#5c6470",
        chest: "#b8860b",
        enchanting_table: "#7c3aed",
        boss_arena: "#2d1b4e",
        portal: "#a855f7",
        redstone_wire: "#b91c1c",
        redstone_torch: "#ef4444",
        redstone_repeater: "#991b1b",
        piston: "#94a3b8",
        lever: "#64748b",
        button: "#78716c",
        pressure_plate: "#9ca3af",
        brewing_stand: "#a855f7",
        farmland: "#5c3a21",
        wheat: "#84cc16",
        carrot: "#f97316",
        potato: "#cab37c",
        cobblestone: "#8c9299",
        mossy_cobblestone: "#6f8b67",
        stone_bricks: "#9aa0a6",
        smooth_stone: "#b0b5ba",
        cobblestone_slab: "#81878e",
        cobblestone_stairs: "#7b8288",
        birch_stairs: "#d9c79e",
        glass: "#93d5f0",
        glass_pane: "#b3e5fc",
        door: "#6f4321",
        bed: "#d32f2f",
        torch: "#ffc107",
        oak_fence: "#b0804f",
        ladder: "#9e6b3b",
        bookshelf: "#8b5a2b",
        composter: "#734b28",
        spruce_trapdoor: "#5c381f"
    };

    const RECIPES = {
        planks: { wood: 1 },
        stick: { wood: 1 },
        crafting_table: { wood: 4 },
        furnace: { stone: 8 },
        chest: { wood: 4 },
        enchanting_table: { obsidian: 4, diamond: 2, book: 1 },
        bread: { wood: 1, grass: 1 },
        torch: { wood: 1, coal_ore: 1 },
        wooden_pickaxe: { wood: 2, stick: 1 },
        wooden_axe: { wood: 3, stick: 1 },
        wooden_house_kit: { wood: 6, dirt: 2 },
        stone_pickaxe: { stone: 3, stick: 2 },
        stone_axe: { stone: 3, stick: 2 },
        iron_pickaxe: { iron_ore: 5, stick: 2 },
        iron_axe: { iron_ore: 3, stick: 2 },
        leather_helmet: { leather: 5 },
        leather_chestplate: { leather: 8 },
        leather_leggings: { leather: 7 },
        leather_boots: { leather: 4 },
        iron_helmet: { iron_ingot: 5 },
        iron_chestplate: { iron_ingot: 8 },
        iron_leggings: { iron_ingot: 7 },
        iron_boots: { iron_ingot: 4 },
        diamond_helmet: { diamond: 5 },
        diamond_chestplate: { diamond: 8 },
        diamond_leggings: { diamond: 7 },
        diamond_boots: { diamond: 4 },
        brewing_stand: { stone: 3, blaze_powder: 1 },
        fishing_rod: { stick: 3, string: 2 },
        wooden_hoe: { wood: 2, stick: 2 },
        stone_hoe: { stone: 2, stick: 2 },
        iron_hoe: { iron_ingot: 2, stick: 2 },
        hoe: { wood: 2, stick: 2 },
        redstone_torch: { redstone_dust: 1, stick: 1 },
        piston: { wood: 3, stone: 4, iron_ingot: 1, redstone_dust: 1 },
        lever: { stone: 1, stick: 1 },
        redstone_repeater: { redstone_torch: 2, redstone_dust: 1, stone: 3 },
        button: { stone: 1 },
        pressure_plate: { stone: 2 }
    };

    const TABLE_ONLY_RECIPES = new Set([
        "furnace",
        "enchanting_table",
        "wooden_pickaxe",
        "wooden_axe",
        "stone_pickaxe",
        "stone_axe",
        "iron_pickaxe",
        "iron_axe",
        "wooden_house_kit",
        "leather_helmet", "leather_chestplate", "leather_leggings", "leather_boots",
        "iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots",
        "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots"
    ]);

    const ARMOR_SLOTS = ["helmet", "chestplate", "leggings", "boots"];
    const ARMOR_MATERIALS = ["leather", "iron", "diamond"];
    const ARMOR_PIECE_COST = { helmet: 5, chestplate: 8, leggings: 7, boots: 4 };
    const ARMOR_DEFENSE = {
        leather: { helmet: 1, chestplate: 3, leggings: 2, boots: 1 },
        iron: { helmet: 3, chestplate: 6, leggings: 5, boots: 3 },
        diamond: { helmet: 6, chestplate: 10, leggings: 8, boots: 6 }
    };
    const ARMOR_MAX_DURABILITY = 100;

    const ENCHANT_DEFS = {
        Sharpness: { maxLevel: 5, target: "sword", desc: "Damage +1/level" },
        Protection: { maxLevel: 4, target: "armor", desc: "Defense +1/level" },
        Efficiency: { maxLevel: 5, target: "pickaxe", desc: "Mining speed +20%/level" },
        Unbreaking: { maxLevel: 3, target: "pickaxe", desc: "Durability +50%/level" }
    };

    const DEFAULT_TRADES = [
        { id: "wood_emerald", inputItem: "wood", inputQty: 10, outputItem: "emerald", outputQty: 1, outputBucket: "inventory", label: "10 wood → 1 emerald" },
        { id: "emerald_bread", inputItem: "emerald", inputQty: 1, outputItem: "bread", outputQty: 3, outputBucket: "food", label: "1 emerald → 3 bread" },
        { id: "iron_emerald", inputItem: "iron_ingot", inputQty: 5, outputItem: "emerald", outputQty: 1, outputBucket: "inventory", label: "5 iron_ingot → 1 emerald" },
        { id: "emerald_pickaxe", inputItem: "emerald", inputQty: 1, outputItem: "iron_pickaxe", outputQty: 1, outputBucket: "inventory", label: "1 emerald → 1 iron_pickaxe" },
        { id: "stone_emerald", inputItem: "stone", inputQty: 20, outputItem: "emerald", outputQty: 1, outputBucket: "inventory", label: "20 stone → 1 emerald" }
    ];

    const SMELT_RECIPES = {
        iron_ore: { output: "iron_ingot", outputBucket: "inventory", durationMs: 6000, requiresFuel: true },
        wood: { output: "charcoal", outputBucket: "inventory", durationMs: 5000, requiresFuel: false },
        raw_meat: { output: "cooked_meat", outputBucket: "food", durationMs: 5500, requiresFuel: true },
        raw_fish: { output: "cooked_fish", outputBucket: "food", durationMs: 4500, requiresFuel: true }
    };

    const FOOD_HUNGER_VALUES = {
        apple: 4,
        bread: 5,
        raw_meat: 2,
        cooked_meat: 6,
        raw_fish: 2,
        cooked_fish: 6,
        carrot: 3,
        potato: 2
    };

    const POTION_RECIPES = {
        sugar: { type: "speed", duration: 60, effect: "Kecepatan +20%", instant: false },
        blaze_powder: { type: "strength", duration: 60, effect: "Damage +2", instant: false },
        glistering_melon: { type: "healing", duration: 0, effect: "+4 HP instan", instant: true },
        ghast_tear: { type: "regeneration", duration: 10, effect: "+1 HP / 2 dtk", instant: false },
        spider_eye: { type: "poison", duration: 10, effect: "Musuh -1 HP / 2 dtk", instant: false },
        nether_wart: { type: "regeneration", duration: 10, effect: "+1 HP / 2 dtk", instant: false },
        glowstone_dust: { type: "strength", duration: 60, effect: "Damage +2", instant: false },
        redstone_dust: { type: "speed", duration: 90, effect: "Kecepatan +20%", instant: false },
        gunpowder: { type: "poison", duration: 12, effect: "Splash Musuh -1 HP / 2 dtk", instant: false }
    };

    const REDSTONE_BLOCKS = new Set([
        "redstone_wire", "redstone_torch", "redstone_repeater", "piston", "lever", "button", "pressure_plate"
    ]);
    const CROP_STAGE_MS = 10000;
    const CROP_MAX_STAGE = 4;

    const FURNACE_MAX_DURABILITY = 10;
    const WORLD_SPAWN = { x: 32, y: 64, z: 34 };

    const TOOL_TIERS = {
        wooden: 1,
        stone: 2,
        iron: 3
    };

    const TOOL_MAX_DURABILITY = {
        wooden: 60,
        stone: 132,
        iron: 250
    };

    const blocks = new Uint8Array(WORLD_X * WORLD_Y * WORLD_Z);
    const heightMap = new Int16Array(WORLD_X * WORLD_Z);
    const biomeMap = new Array(WORLD_X * WORLD_Z);
    const flowerPositions = [];
    let totalSolidBlocks = 0;

    function idxOf(x, ly, z) {
        return (ly * WORLD_Z + z) * WORLD_X + x;
    }

    function inLocalBounds(x, ly, z) {
        return x >= 0 && x < WORLD_X && ly >= 0 && ly < WORLD_Y && z >= 0 && z < WORLD_Z;
    }

    function getLocalBlock(x, ly, z) {
        if (!inLocalBounds(x, ly, z)) return BID.air;
        return blocks[idxOf(x, ly, z)];
    }

    function setLocalBlockRaw(x, ly, z, bid) {
        if (!inLocalBounds(x, ly, z)) return false;
        const i = idxOf(x, ly, z);
        const prev = blocks[i];
        if (prev === bid) return false;
        if (prev === BID.air && bid !== BID.air) totalSolidBlocks++;
        if (prev !== BID.air && bid === BID.air) totalSolidBlocks--;
        blocks[i] = bid;
        return true;
    }

    function getBlockType(x, wy, z) {
        const ly = Math.round(wy) - BASE_Y_OFFSET;
        const bid = getLocalBlock(Math.round(x), ly, Math.round(z));
        return bid === BID.air ? null : (ID_TO_NAME[bid] || null);
    }

    function isOpaque(bid) {
        return bid !== BID.air &&
            bid !== BID.water &&
            bid !== BID.leaves &&
            bid !== BID.flower &&
            bid !== BID.glass &&
            bid !== BID.glass_pane &&
            bid !== BID.torch &&
            bid !== BID.oak_fence &&
            bid !== BID.ladder &&
            bid !== BID.spruce_trapdoor &&
            bid !== BID.cobblestone_slab;
    }

    function isTransparent(bid) {
        return bid === BID.water || bid === BID.leaves || bid === BID.glass || bid === BID.glass_pane;
    }

    // --- Deterministic Noise Helpers (Perlin/Value FBM) ---
    function hash2(x, z) {
        let n = Math.sin(x * 127.1 + z * 311.7 + 42.19) * 43758.5453123;
        return n - Math.floor(n);
    }

    function hash3(x, y, z) {
        let n = Math.sin(x * 127.1 + y * 269.5 + z * 311.7 + 13.37) * 43758.5453123;
        return n - Math.floor(n);
    }

    function fade(t) {
        return t * t * (3 - 2 * t);
    }

    function lerp(a, b, t) {
        return a + (b - a) * t;
    }

    function valueNoise2D(x, z) {
        const xi = Math.floor(x);
        const zi = Math.floor(z);
        const xf = fade(x - xi);
        const zf = fade(z - zi);
        const a = hash2(xi, zi);
        const b = hash2(xi + 1, zi);
        const c = hash2(xi, zi + 1);
        const d = hash2(xi + 1, zi + 1);
        return lerp(lerp(a, b, xf), lerp(c, d, xf), zf);
    }

    function fbm2D(x, z, octaves) {
        let val = 0;
        let amp = 0.5;
        let freq = 1;
        let norm = 0;
        for (let i = 0; i < octaves; i++) {
            val += valueNoise2D(x * freq, z * freq) * amp;
            norm += amp;
            amp *= 0.5;
            freq *= 2.02;
        }
        return val / norm;
    }

    // --- World Metadata ---
    const villageInfo = {
        pos: { x: 28, y: 64, z: 32 },
        houses: 4
    };

    const cavesInfo = [
        { name: "Gua Besi Utara", pos: { x: 14, y: 57, z: 16 }, radius: 5, ores: "iron_ore, coal_ore" },
        { name: "Gua Berlian Timur", pos: { x: 46, y: 55, z: 46 }, radius: 5, ores: "diamond_ore, iron_ore" },
        { name: "Gua Batu Selatan", pos: { x: 20, y: 56, z: 50 }, radius: 4, ores: "coal_ore, iron_ore" }
    ];

    const steveState = {
        pos: { x: WORLD_SPAWN.x, y: WORLD_SPAWN.y, z: WORLD_SPAWN.z },
        health: 20,
        maxHealth: 20,
        hunger: 20,
        maxHunger: 20,
        saturation: 5,
        food: {
            apple: 2,
            bread: 1,
            raw_meat: 2,
            cooked_meat: 0,
            raw_fish: 1,
            cooked_fish: 0,
            carrot: 1,
            potato: 1
        },
        potions: [], // [{type, duration, effect}]
        potionStock: {
            speed: 1,
            strength: 0,
            healing: 1,
            regeneration: 0,
            poison: 0
        },
        fishingRod: { tier: "wooden", durability: 64, maxDurability: 64 },
        seeds: { wheat: 4, carrot: 3, potato: 3 },
        crops: [], // [{pos, type, stage, plantedAt}]
        redstone: { wires: [], pistons: [], levers: [] },
        armor: {
            helmet: null,
            chestplate: null,
            leggings: null,
            boots: null
        },
        armorDurability: {
            helmet: 0,
            chestplate: 0,
            leggings: 0,
            boots: 0
        },
        xp: 12,
        enchantments: {
            pickaxe: [],
            sword: [],
            armor: []
        },
        trades: DEFAULT_TRADES.slice(),
        facingYaw: 0,
        tools: {
            pickaxe: { tier: "wooden", durability: TOOL_MAX_DURABILITY.wooden, maxDurability: TOOL_MAX_DURABILITY.wooden },
            axe: { tier: "wooden", durability: TOOL_MAX_DURABILITY.wooden, maxDurability: TOOL_MAX_DURABILITY.wooden },
            hoe: { tier: "wooden", durability: TOOL_MAX_DURABILITY.wooden, maxDurability: TOOL_MAX_DURABILITY.wooden }
        },
        inventory: {
            wood: 12,
            stone: 20,
            dirt: 4,
            grass: 4,
            sand: 0,
            leaves: 0,
            planks: 4,
            stick: 6,
            coal_ore: 3,
            charcoal: 0,
            iron_ore: 4,
            iron_ingot: 6,
            diamond_ore: 0,
            diamond: 5,
            leather: 10,
            obsidian: 4,
            book: 1,
            lapis_lazuli: 6,
            emerald: 3,
            xp_bottle: 2,
            ender_dragon_egg: 0,
            crafting_table: 1,
            furnace: 1,
            enchanting_table: 0,
            brewing_stand: 1,
            chest: 0,
            wooden_pickaxe: 1,
            wooden_axe: 1,
            hoe: 1,
            redstone_dust: 16,
            redstone_wire: 12,
            redstone_torch: 4,
            redstone_repeater: 2,
            piston: 2,
            sticky_piston: 1,
            lever: 2,
            button: 2,
            pressure_plate: 2,
            water_bottle: 4,
            nether_wart: 3,
            sugar: 3,
            glowstone_dust: 2,
            gunpowder: 2,
            spider_eye: 2,
            ghast_tear: 2,
            blaze_powder: 2,
            glistering_melon: 2,
            fishing_rod: 1,
            raw_fish: 2,
            cooked_fish: 0,
            string: 6,
            leather_boots: 0,
            treasure_map: 0,
            wheat_seeds: 4,
            carrot_seeds: 3,
            potato_seeds: 3,
            wheat: 0,
            carrot: 1,
            potato: 1,
            bone_meal: 4
        }
    };

    const bossState = {
        active: false,
        name: "Ender Dragon",
        hp: 300,
        maxHp: 300,
        phase: 1,
        pos: { x: 32, y: 69, z: 27 },
        lastAttackMs: 0,
        dodgeUntilMs: 0,
        fireballNote: "",
        defeatedCount: 0
    };
    let bossMesh = null;
    let bossLeftWing = null;
    let bossRightWing = null;

    const furnaceDurabilityMap = {};
    const smeltingState = {
        active: false,
        input: "",
        fuel: "",
        output: "",
        progress: 0,
        durationMs: 0,
        pos: null
    };

    // Survival tick accumulators
    let lastSurvivalTickTime = performance.now();
    let hungerDrainAccumMs = 0;
    let healthRegenAccumMs = 0;
    let starvationDamageAccumMs = 0;
    let lastMoveTimeMs = 0;
    let lastCombatTimeMs = 0;
    let lastZombieHitTimeMs = 0;
    let lastMoveCooldownMs = 0;

    const dropItems = [];
    let nextDropId = 1;
    const miningState = {
        active: false,
        blockType: "",
        progress: 0,
        durationMs: 0,
        pos: null,
        toolUsed: "hand"
    };
    let audioCtx = null;

    const villagers = [];
    const zombies = [];
    let lastActionSummary = "Dunia 64×64×32 siap!";
    let walkAnimPhase = 0;
    let swingTimer = 0;

    // Camera orbit offset (touch drag)
    let camYaw = -0.65;
    let camPitch = 0.52;
    let camDistance = 12.5;

    function getBiomeAt(x, z) {
        const cx = Math.max(0, Math.min(WORLD_X - 1, Math.round(x)));
        const cz = Math.max(0, Math.min(WORLD_Z - 1, Math.round(z)));
        return biomeMap[cz * WORLD_X + cx] || "plains";
    }

    function computeBiome(x, z) {
        // Meandering river running diagonally through the map
        const riverCenterZ = 20 + Math.sin(x * 0.095) * 7.5 + Math.cos(x * 0.04) * 3.0;
        const distRiver = Math.abs(z - riverCenterZ);
        if (distRiver < 3.1 && x > 4) return "river";
        if (distRiver < 5.2 && x > 2) return "beach";

        // Northwest mountain massif
        const mDist = Math.hypot((x - 12) / 16, (z - 12) / 16);
        if (mDist < 1.05 && fbm2D(x * 0.07, z * 0.07, 3) > 0.36) return "mountain";

        // Lush forest on the east & southeast
        const fNoise = fbm2D(x * 0.06 + 11.4, z * 0.06 + 7.2, 3);
        if (x >= 38 && z >= 22 && fNoise > 0.34) return "forest";
        if (x <= 18 && z >= 40 && fNoise > 0.42) return "forest";

        // Beach edge along far south border
        if (z >= WORLD_Z - 5) return "beach";

        return "plains";
    }

    function placeTree(tx, groundLy, tz, tall) {
        const trunkH = tall ? (4 + Math.floor(hash2(tx, tz) * 2)) : 3;
        for (let dy = 1; dy <= trunkH; dy++) {
            setLocalBlockRaw(tx, groundLy + dy, tz, BID.wood);
        }
        const topLy = groundLy + trunkH;
        for (let dx = -2; dx <= 2; dx++) {
            for (let dz = -2; dz <= 2; dz++) {
                for (let dy = -1; dy <= 1; dy++) {
                    const manhattan = Math.abs(dx) + Math.abs(dz) + Math.abs(dy);
                    if (manhattan <= (dy === 1 ? 2 : 3)) {
                        const lx = tx + dx;
                        const lz = tz + dz;
                        const ly = topLy + dy;
                        if (getLocalBlock(lx, ly, lz) === BID.air) {
                            setLocalBlockRaw(lx, ly, lz, BID.leaves);
                        }
                    }
                }
            }
        }
    }

    function buildHouse(hx, baseLy, hz, w, d) {
        // Foundation
        for (let x = hx; x < hx + w; x++) {
            for (let z = hz; z < hz + d; z++) {
                setLocalBlockRaw(x, baseLy, z, BID.stone);
                for (let y = baseLy + 1; y <= baseLy + 4; y++) {
                    setLocalBlockRaw(x, y, z, BID.air);
                }
            }
        }
        // Walls
        const wallH = 3;
        for (let y = baseLy + 1; y <= baseLy + wallH; y++) {
            for (let x = hx; x < hx + w; x++) {
                for (let z = hz; z < hz + d; z++) {
                    const edgeX = (x === hx || x === hx + w - 1);
                    const edgeZ = (z === hz || z === hz + d - 1);
                    if (!edgeX && !edgeZ) continue;
                    // Doorway on south face center
                    if (z === hz + d - 1 && x === hx + Math.floor(w / 2) && y <= baseLy + 2) {
                        setLocalBlockRaw(x, y, z, BID.air);
                        continue;
                    }
                    const bid = (edgeX && edgeZ) ? BID.wood : BID.planks;
                    setLocalBlockRaw(x, y, z, bid);
                }
            }
        }
        // Roof
        for (let x = hx; x < hx + w; x++) {
            for (let z = hz; z < hz + d; z++) {
                setLocalBlockRaw(x, baseLy + wallH + 1, z, BID.wood);
            }
        }
    }

    function buildInitialWorld() {
        blocks.fill(BID.air);
        flowerPositions.length = 0;
        totalSolidBlocks = 0;
        villagers.length = 0;
        zombies.length = 0;

        // 1. Terrain Heightmap + Biomes + Subsurface Ores
        for (let x = 0; x < WORLD_X; x++) {
            for (let z = 0; z < WORLD_Z; z++) {
                const biome = computeBiome(x, z);
                biomeMap[z * WORLD_X + x] = biome;

                const n = fbm2D(x * 0.055, z * 0.055, 4);
                let surfaceLy;
                if (biome === "river") {
                    surfaceLy = SEA_LEVEL_LOCAL - 3 + Math.floor(n * 2);
                } else if (biome === "beach") {
                    surfaceLy = SEA_LEVEL_LOCAL - 1 + Math.floor(n * 2);
                } else if (biome === "mountain") {
                    const mDist = Math.hypot((x - 12) / 16, (z - 12) / 16);
                    const peakBoost = Math.max(0, 1.0 - mDist) * 14;
                    surfaceLy = SEA_LEVEL_LOCAL + 4 + Math.floor(n * 7 + peakBoost);
                } else if (biome === "forest") {
                    surfaceLy = SEA_LEVEL_LOCAL + 1 + Math.floor(n * 4);
                } else {
                    surfaceLy = SEA_LEVEL_LOCAL + 1 + Math.floor(n * 2);
                }
                surfaceLy = Math.max(4, Math.min(WORLD_Y - 7, surfaceLy));
                heightMap[z * WORLD_X + x] = surfaceLy;

                for (let ly = 0; ly <= surfaceLy; ly++) {
                    let bid = BID.stone;
                    if (ly === surfaceLy) {
                        if (biome === "beach" || biome === "river") {
                            bid = BID.sand;
                        } else if (biome === "mountain") {
                            bid = (ly >= 22) ? BID.snow : BID.stone;
                        } else {
                            bid = BID.grass;
                        }
                    } else if (ly >= surfaceLy - 2 && biome !== "mountain") {
                        bid = (biome === "beach" || biome === "river") ? BID.sand : BID.dirt;
                    } else {
                        // Ores deep inside stone
                        const r = hash3(x, ly, z);
                        if (ly <= 6 && r > 0.965) {
                            bid = BID.diamond_ore;
                        } else if (ly <= 14 && r > 0.92) {
                            bid = BID.iron_ore;
                        } else if (r > 0.87) {
                            bid = BID.coal_ore;
                        } else {
                            bid = BID.stone;
                        }
                    }
                    setLocalBlockRaw(x, ly, z, bid);
                }

                // Fill water up to sea level in river & low shores
                if (surfaceLy < SEA_LEVEL_LOCAL) {
                    for (let ly = surfaceLy + 1; ly <= SEA_LEVEL_LOCAL; ly++) {
                        setLocalBlockRaw(x, ly, z, BID.water);
                    }
                }
            }
        }

        // 2. Carve Underground Caves (Y local < 10)
        for (const cave of cavesInfo) {
            const cx = cave.pos.x;
            const cy = cave.pos.y - BASE_Y_OFFSET; // local y < 10
            const cz = cave.pos.z;
            const rad = cave.radius;
            for (let dx = -rad - 1; dx <= rad + 1; dx++) {
                for (let dy = -3; dy <= 3; dy++) {
                    for (let dz = -rad - 1; dz <= rad + 1; dz++) {
                        const x = cx + dx;
                        const ly = cy + dy;
                        const z = cz + dz;
                        if (!inLocalBounds(x, ly, z) || ly < 1 || ly >= 11) continue;
                        const dist = Math.hypot(dx / rad, dy / 2.8, dz / rad);
                        const wobble = hash3(x * 0.6, ly * 0.6, z * 0.6) * 0.25;
                        if (dist < 0.95 + wobble) {
                            setLocalBlockRaw(x, ly, z, BID.air);
                        } else if (dist < 1.25 && dy <= 1) {
                            // Line cave shell with visible ores
                            const oreR = hash3(x, ly + 5, z);
                            if (ly <= 4 && oreR > 0.86) {
                                setLocalBlockRaw(x, ly, z, BID.diamond_ore);
                            } else if (oreR > 0.68) {
                                setLocalBlockRaw(x, ly, z, BID.iron_ore);
                            } else if (oreR > 0.45) {
                                setLocalBlockRaw(x, ly, z, BID.coal_ore);
                            }
                        }
                    }
                }
            }
        }

        // Carve a small surface cave shaft at the primary cave so players can inspect it
        const primaryCave = cavesInfo[0];
        const pcx = primaryCave.pos.x;
        const pcz = primaryCave.pos.z;
        const pcy = primaryCave.pos.y - BASE_Y_OFFSET;
        for (let ly = pcy; ly <= heightMap[pcz * WORLD_X + pcx] + 1; ly++) {
            for (let dx = -1; dx <= 1; dx++) {
                for (let dz = -1; dz <= 1; dz++) {
                    setLocalBlockRaw(pcx + dx, ly, pcz + dz, BID.air);
                }
            }
        }

        // 3. Flatten Village Area (plains) + Build 4 Houses + Dirt Paths
        const vx = villageInfo.pos.x;
        const vz = villageInfo.pos.z;
        const villageGroundLy = SEA_LEVEL_LOCAL + 1;
        villageInfo.pos.y = villageGroundLy + BASE_Y_OFFSET + 1;

        for (let x = vx - 10; x <= vx + 12; x++) {
            for (let z = vz - 9; z <= vz + 11; z++) {
                if (!inLocalBounds(x, villageGroundLy, z)) continue;
                for (let ly = villageGroundLy + 1; ly < WORLD_Y; ly++) {
                    setLocalBlockRaw(x, ly, z, BID.air);
                }
                for (let ly = SEA_LEVEL_LOCAL - 1; ly < villageGroundLy; ly++) {
                    setLocalBlockRaw(x, ly, z, BID.dirt);
                }
                setLocalBlockRaw(x, villageGroundLy, z, BID.grass);
                heightMap[z * WORLD_X + x] = villageGroundLy;
                biomeMap[z * WORLD_X + x] = "plains";
            }
        }

        // Dirt path crossroad
        for (let x = vx - 8; x <= vx + 10; x++) {
            setLocalBlockRaw(x, villageGroundLy, vz + 2, BID.dirt_path);
            setLocalBlockRaw(x, villageGroundLy, vz + 3, BID.dirt_path);
        }
        for (let z = vz - 6; z <= vz + 8; z++) {
            setLocalBlockRaw(vx + 2, villageGroundLy, z, BID.dirt_path);
        }

        // 4 Village Houses
        buildHouse(vx - 6, villageGroundLy, vz - 5, 5, 5);
        buildHouse(vx + 5, villageGroundLy, vz - 5, 5, 5);
        buildHouse(vx - 6, villageGroundLy, vz + 5, 5, 5);
        buildHouse(vx + 5, villageGroundLy, vz + 5, 5, 5);

        // Starter Crafting Table, Furnace, Enchanting Table, Chest & End Portal near spawn
        const stationY = villageGroundLy + 1;
        setLocalBlockRaw(31, stationY, 34, BID.crafting_table);
        setLocalBlockRaw(33, stationY, 34, BID.furnace);
        setLocalBlockRaw(31, stationY, 33, BID.chest);
        setLocalBlockRaw(32, stationY, 33, BID.enchanting_table);
        // Small boss arena platform north of village
        for (let bx = 30; bx <= 34; bx++) {
            for (let bz = 25; bz <= 29; bz++) {
                setLocalBlockRaw(bx, villageGroundLy, bz, BID.boss_arena);
            }
        }
        setLocalBlockRaw(32, stationY, 27, BID.portal);
        furnaceDurabilityMap[`33,${stationY + BASE_Y_OFFSET},34`] = FURNACE_MAX_DURABILITY;

        // Starter Brewing Stand next to Steve
        setLocalBlockRaw(34, stationY, 34, BID.brewing_stand);

        // Starter Fishing Pond next to spawn
        for (let px = 35; px <= 37; px++) {
            for (let pz = 35; pz <= 37; pz++) {
                setLocalBlockRaw(px, villageGroundLy, pz, BID.water);
            }
        }

        // Starter Farmland Plot with initial wheat & carrot
        setLocalBlockRaw(30, villageGroundLy, 36, BID.farmland);
        setLocalBlockRaw(31, villageGroundLy, 36, BID.farmland);
        setLocalBlockRaw(30, villageGroundLy, 37, BID.farmland);
        setLocalBlockRaw(31, villageGroundLy, 37, BID.farmland);
        setLocalBlockRaw(30, stationY, 36, BID.wheat);
        setLocalBlockRaw(31, stationY, 36, BID.carrot);
        steveState.crops.push(
            { pos: { x: 30, y: stationY + BASE_Y_OFFSET, z: 36 }, type: "wheat", stage: 1, plantedAt: Date.now() },
            { pos: { x: 31, y: stationY + BASE_Y_OFFSET, z: 36 }, type: "carrot", stage: 2, plantedAt: Date.now() }
        );

        // Starter Redstone Circuit: lever -> wire -> piston -> door block
        setLocalBlockRaw(29, stationY, 33, BID.lever);
        setLocalBlockRaw(30, stationY, 33, BID.redstone_wire);
        setLocalBlockRaw(30, stationY, 32, BID.piston);
        setLocalBlockRaw(30, stationY, 31, BID.wood);
        registerRedstoneBlock(29, stationY + BASE_Y_OFFSET, 33, "lever", false);
        registerRedstoneBlock(30, stationY + BASE_Y_OFFSET, 33, "redstone_wire", false);
        registerRedstoneBlock(30, stationY + BASE_Y_OFFSET, 32, "piston", false);

        // 4. Spawn Trees & Flowers across plains and forest
        for (let x = 2; x < WORLD_X - 2; x += 3) {
            for (let z = 2; z < WORLD_Z - 2; z += 3) {
                // Keep village clear of trees
                if (x >= vx - 12 && x <= vx + 14 && z >= vz - 11 && z <= vz + 13) continue;
                const biome = getBiomeAt(x, z);
                const groundLy = heightMap[z * WORLD_X + x];
                if (groundLy <= SEA_LEVEL_LOCAL) continue;

                const r = hash2(x * 1.3, z * 1.7);
                if (biome === "forest" && r > 0.35) {
                    placeTree(x, groundLy, z, r > 0.72);
                } else if (biome === "plains" && r > 0.88) {
                    placeTree(x, groundLy, z, false);
                } else if (biome === "plains" && r > 0.55) {
                    flowerPositions.push({ x, y: groundLy + 1, z });
                }
            }
        }

        // 5. Spawn 3 Villagers in the Village
        const villagerOffsets = [
            { dx: 1, dz: 2, name: "Villager Petani" },
            { dx: 4, dz: 3, name: "Villager Pandai Besi" },
            { dx: -1, dz: 3, name: "Villager Pedagang" }
        ];
        villagerOffsets.forEach((v, i) => {
            villagers.push({
                id: `villager_${i + 1}`,
                type: "villager",
                name: v.name,
                pos: {
                    x: vx + v.dx,
                    y: villageGroundLy + BASE_Y_OFFSET + 1,
                    z: vz + v.dz
                },
                homeX: vx + v.dx,
                homeZ: vz + v.dz,
                health: 20,
                trades: DEFAULT_TRADES.slice()
            });
        });

        // 6. Spawn 7 Zombies (caves + forest/mountain shadows)
        const zombieSeeds = [
            { x: cavesInfo[0].pos.x + 1, y: cavesInfo[0].pos.y, z: cavesInfo[0].pos.z },
            { x: cavesInfo[1].pos.x, y: cavesInfo[1].pos.y, z: cavesInfo[1].pos.z + 1 },
            { x: cavesInfo[2].pos.x - 1, y: cavesInfo[2].pos.y, z: cavesInfo[2].pos.z },
            { x: 46, z: 30 },
            { x: 50, z: 38 },
            { x: 16, z: 36 },
            { x: 42, z: 12 }
        ];
        zombieSeeds.forEach((s, idx) => {
            const zy = typeof s.y === "number" ? s.y : getSurfaceY(s.x, s.z);
            zombies.push({
                id: `zombie_${idx + 1}`,
                type: "zombie",
                pos: { x: s.x, y: zy, z: s.z },
                health: 16,
                phase: idx * 1.1
            });
        });

        // Place Steve cleanly near the village road
        steveState.pos.x = vx + 2;
        steveState.pos.z = vz + 3;
        steveState.pos.y = getSurfaceY(steveState.pos.x, steveState.pos.z);
    }

    function getSurfaceY(x, z) {
        const cx = Math.max(0, Math.min(WORLD_X - 1, Math.round(x)));
        const cz = Math.max(0, Math.min(WORLD_Z - 1, Math.round(z)));
        for (let ly = WORLD_Y - 1; ly >= 0; ly--) {
            const bid = getLocalBlock(cx, ly, cz);
            if (bid !== BID.air && bid !== BID.water && bid !== BID.flower) {
                return ly + BASE_Y_OFFSET + 1;
            }
        }
        return SEA_LEVEL_LOCAL + BASE_Y_OFFSET + 1;
    }

    function getNearbyBlocks(radius, maxCount) {
        const r = radius || 3;
        const limit = maxCount || 12;
        const sx = Math.round(steveState.pos.x);
        const sy = Math.round(steveState.pos.y);
        const sz = Math.round(steveState.pos.z);
        const list = [];

        for (let dx = -r; dx <= r; dx++) {
            for (let dy = -2; dy <= 3; dy++) {
                for (let dz = -r; dz <= r; dz++) {
                    const bx = sx + dx;
                    const by = sy + dy;
                    const bz = sz + dz;
                    const type = getBlockType(bx, by, bz);
                    if (type && type !== "air") {
                        const dist = Math.hypot(dx, dy, dz);
                        list.push({ type, pos: { x: bx, y: by, z: bz }, dist });
                    }
                }
            }
        }
        list.sort((a, b) => a.dist - b.dist);
        return list.slice(0, limit).map(({ type, pos }) => ({ type, pos }));
    }

    function getNearbyEntities(maxDist) {
        const limitDist = maxDist || 18;
        const result = [];
        for (const z of zombies) {
            if (z.health <= 0) continue;
            const d = Math.hypot(z.pos.x - steveState.pos.x, z.pos.y - steveState.pos.y, z.pos.z - steveState.pos.z);
            if (d <= limitDist) {
                result.push({
                    id: z.id,
                    type: z.type,
                    pos: { x: Math.round(z.pos.x), y: Math.round(z.pos.y), z: Math.round(z.pos.z) },
                    health: z.health,
                    dist: Math.round(d * 10) / 10
                });
            }
        }
        for (const v of villagers) {
            const d = Math.hypot(v.pos.x - steveState.pos.x, v.pos.y - steveState.pos.y, v.pos.z - steveState.pos.z);
            if (d <= limitDist) {
                result.push({
                    id: v.id,
                    type: v.type,
                    name: v.name,
                    pos: { x: Math.round(v.pos.x), y: Math.round(v.pos.y), z: Math.round(v.pos.z) },
                    health: v.health,
                    dist: Math.round(d * 10) / 10
                });
            }
        }
        result.sort((a, b) => a.dist - b.dist);
        return result.slice(0, 12);
    }

    // FPS / Performance tracking
    let frameCounter = 0;
    let lastFpsSampleTime = performance.now();
    let currentFps = 30;
    let renderDistanceChunks = 3; // Dynamically lowers if FPS < 15
    let renderedChunkCount = TOTAL_CHUNKS;

    function cloneTool(tool) {
        if (!tool) return null;
        return {
            tier: tool.tier,
            durability: tool.durability,
            maxDurability: tool.maxDurability
        };
    }

    function stationKey(x, y, z) {
        return `${Math.round(x)},${Math.round(y)},${Math.round(z)}`;
    }

    function findNearestStation(blockType, maxDist) {
        const wantedBid = BID[blockType];
        if (!wantedBid) return null;
        const sx = Math.round(steveState.pos.x);
        const sy = Math.round(steveState.pos.y) - BASE_Y_OFFSET;
        const sz = Math.round(steveState.pos.z);
        const r = Math.ceil(maxDist || 2.2);
        let best = null;
        let bestDist = Infinity;

        for (let dx = -r; dx <= r; dx++) {
            for (let dy = -2; dy <= 2; dy++) {
                for (let dz = -r; dz <= r; dz++) {
                    const x = sx + dx;
                    const ly = sy + dy;
                    const z = sz + dz;
                    if (!inLocalBounds(x, ly, z)) continue;
                    if (blocks[idxOf(x, ly, z)] !== wantedBid) continue;
                    const dist = Math.hypot(dx, dy, dz);
                    if (dist <= maxDist && dist < bestDist) {
                        bestDist = dist;
                        best = { x: x, y: ly + BASE_Y_OFFSET, z: z, dist: dist };
                    }
                }
            }
        }
        return best;
    }

    function totalFoodCount() {
        return (steveState.food.apple || 0) +
            (steveState.food.bread || 0) +
            (steveState.food.raw_meat || 0) +
            (steveState.food.cooked_meat || 0) +
            (steveState.food.raw_fish || 0) +
            (steveState.food.cooked_fish || 0) +
            (steveState.food.carrot || 0) +
            (steveState.food.potato || 0);
    }

    function getEnchantLevel(category, enchantName) {
        const list = (steveState.enchantments && steveState.enchantments[category]) || [];
        let best = 0;
        for (let i = 0; i < list.length; i++) {
            if (list[i].name.toLowerCase() === enchantName.toLowerCase()) {
                best = Math.max(best, list[i].level || 0);
            }
        }
        return best;
    }

    function getTotalDefense() {
        let def = 0;
        for (const slot of ARMOR_SLOTS) {
            const piece = steveState.armor[slot];
            if (!piece) continue;
            const mat = ARMOR_MATERIALS.find(m => piece.startsWith(`${m}_`));
            if (mat && ARMOR_DEFENSE[mat] && ARMOR_DEFENSE[mat][slot]) {
                def += ARMOR_DEFENSE[mat][slot];
            }
        }
        def += getEnchantLevel("armor", "Protection");
        return def;
    }

    function findNearestVillager(maxDist) {
        let best = null;
        let bestDist = Infinity;
        for (const v of villagers) {
            const d = Math.hypot(
                v.pos.x - steveState.pos.x,
                v.pos.y - steveState.pos.y,
                v.pos.z - steveState.pos.z
            );
            if (d <= (maxDist || 2.4) && d < bestDist) {
                bestDist = d;
                best = { ref: v, dist: d };
            }
        }
        return best;
    }

    function syncGlobalState() {
        const currentBiome = getBiomeAt(steveState.pos.x, steveState.pos.z);
        const nearbyEntities = getNearbyEntities(24);
        const aliveZombies = nearbyEntities.filter(e => e.type === "zombie");
        const nearTable = findNearestStation("crafting_table", 2.1);
        const nearFurnace = findNearestStation("furnace", 2.1);
        const nearEnchant = findNearestStation("enchanting_table", 2.5);
        const nearBrewing = findNearestStation("brewing_stand", 2.6);
        const nearWater = findNearestBlock("water", steveState.pos, 4.0);
        const nearFarmland = findNearestBlock("farmland", steveState.pos, 4.0);
        const nearPortal = findNearestStation("portal", 2.8);
        const nearVillager = findNearestVillager(2.6);
        const fKey = nearFurnace ? stationKey(nearFurnace.x, nearFurnace.y, nearFurnace.z) : null;
        const fDur = fKey != null ? (furnaceDurabilityMap[fKey] ?? FURNACE_MAX_DURABILITY) : 0;
        const speedBonus = hasActivePotion("speed") ? 1.2 : 1.0;

        window.gameState = {
            steve: {
                pos: {
                    x: Math.round(steveState.pos.x),
                    y: Math.round(steveState.pos.y),
                    z: Math.round(steveState.pos.z)
                },
                health: steveState.health,
                maxHealth: steveState.maxHealth,
                hunger: steveState.hunger,
                maxHunger: steveState.maxHunger,
                xp: steveState.xp,
                level: Math.floor(steveState.xp / 5) + 1,
                saturation: Math.round(steveState.saturation * 10) / 10,
                speedMultiplier: Math.round((steveState.hunger < 6 ? 0.7 : 1.0) * speedBonus * 100) / 100,
                food: Object.assign({}, steveState.food),
                potions: steveState.potions.map(p => ({ type: p.type, duration: Math.max(0, Math.ceil(p.duration)), effect: p.effect })),
                potionStock: Object.assign({}, steveState.potionStock),
                fishing_rod: Boolean(steveState.fishingRod || (steveState.inventory.fishing_rod || 0) > 0),
                seeds: Object.assign({}, steveState.seeds),
                crops: steveState.crops.map(c => ({
                    pos: [c.pos.x, c.pos.y, c.pos.z],
                    type: c.type,
                    stage: c.stage,
                    mature: c.stage >= CROP_MAX_STAGE
                })),
                redstone: {
                    wires: steveState.redstone.wires.length,
                    pistons: steveState.redstone.pistons.length,
                    levers: steveState.redstone.levers.length,
                    poweredCount: countPoweredRedstone(),
                    viewMode: redstoneViewMode
                },
                armor: Object.assign({}, steveState.armor),
                armorDurability: Object.assign({}, steveState.armorDurability),
                defense: getTotalDefense(),
                enchantments: {
                    pickaxe: (steveState.enchantments.pickaxe || []).slice(),
                    sword: (steveState.enchantments.sword || []).slice(),
                    armor: (steveState.enchantments.armor || []).slice()
                },
                tools: {
                    pickaxe: cloneTool(steveState.tools.pickaxe),
                    axe: cloneTool(steveState.tools.axe),
                    hoe: cloneTool(steveState.tools.hoe)
                },
                inventory: Object.assign({}, steveState.inventory)
            },
            boss: {
                active: bossState.active,
                name: bossState.name,
                hp: bossState.hp,
                maxHp: bossState.maxHp,
                phase: bossState.phase,
                pos: { x: Math.round(bossState.pos.x), y: Math.round(bossState.pos.y), z: Math.round(bossState.pos.z) },
                fireballNote: bossState.fireballNote,
                defeatedCount: bossState.defeatedCount
            },
            boss_active: bossState.active,
            brewing: {
                active: brewingState.active,
                ingredient: brewingState.ingredient,
                output: brewingState.output,
                progress: Math.round(brewingState.progress * 100) / 100
            },
            fishing: {
                active: fishingState.active,
                progress: Math.round(fishingState.progress * 100) / 100,
                lastCatch: fishingState.lastCatch
            },
            redstoneView: redstoneViewMode,
            trades: DEFAULT_TRADES.map(t => ({
                id: t.id,
                inputItem: t.inputItem,
                inputQty: t.inputQty,
                outputItem: t.outputItem,
                outputQty: t.outputQty,
                label: t.label
            })),
            stations: {
                nearCraftingTable: nearTable != null,
                craftingTablePos: nearTable ? { x: nearTable.x, y: nearTable.y, z: nearTable.z } : null,
                nearFurnace: nearFurnace != null,
                furnacePos: nearFurnace ? { x: nearFurnace.x, y: nearFurnace.y, z: nearFurnace.z } : null,
                furnaceDurability: nearFurnace ? fDur : 0,
                furnaceMaxDurability: FURNACE_MAX_DURABILITY,
                nearEnchantingTable: nearEnchant != null,
                enchantingTablePos: nearEnchant ? { x: nearEnchant.x, y: nearEnchant.y, z: nearEnchant.z } : null,
                nearBrewingStand: nearBrewing != null,
                nearWater: nearWater != null,
                nearFarmland: nearFarmland != null,
                nearVillager: nearVillager != null,
                villagerName: nearVillager ? nearVillager.ref.name : "",
                nearPortal: nearPortal != null,
                foodCount: totalFoodCount()
            },
            smelting: {
                active: smeltingState.active,
                input: smeltingState.input,
                fuel: smeltingState.fuel,
                output: smeltingState.output,
                progress: Math.round(smeltingState.progress * 100) / 100,
                durationMs: smeltingState.durationMs
            },
            biome: currentBiome,
            world: {
                gridSize: WORLD_X,
                baseY: BASE_Y_OFFSET,
                totalBlocks: totalSolidBlocks,
                biome: currentBiome,
                time: "day",
                fps: currentFps,
                render_distance: renderDistanceChunks,
                chunks_rendered: renderedChunkCount,
                chunks_total: TOTAL_CHUNKS
            },
            world_size: [WORLD_X, WORLD_Y, WORLD_Z],
            nearby_blocks: getNearbyBlocks(3, 12),
            nearby_entities: nearbyEntities,
            entities: aliveZombies,
            drop_items: dropItems.map(d => ({
                id: d.id,
                type: d.type,
                pos: { x: Math.round(d.pos.x), y: Math.round(d.pos.y), z: Math.round(d.pos.z) }
            })),
            mining: {
                active: miningState.active,
                blockType: miningState.blockType,
                progress: Math.round(miningState.progress * 100) / 100,
                durationMs: miningState.durationMs,
                toolUsed: miningState.toolUsed,
                pos: miningState.pos ? { x: miningState.pos.x, y: miningState.pos.y, z: miningState.pos.z } : null
            },
            village: {
                pos: [villageInfo.pos.x, villageInfo.pos.y, villageInfo.pos.z],
                houses: villageInfo.houses
            },
            caves: cavesInfo.map(c => ({
                name: c.name,
                pos: [c.pos.x, c.pos.y, c.pos.z],
                ores: c.ores
            })),
            last_action: lastActionSummary
        };
        return window.gameState;
    }

    // =========================================================================
    // Optimized Three.js Chunk Renderer (Face-Culled BufferGeometry + Frustum Culling + LOD + InstancedMesh)
    // =========================================================================
    let useThree = false;
    let scene, camera, renderer, frustum, projScreenMatrix;
    let steveGroup, leftArm, rightArm, leftLeg, rightLeg;
    let villagerMeshes = [];
    let zombieMeshes = [];
    let flowerInstanced = null;
    let solidChunkMat = null;
    let transChunkMat = null;
    let fallbackCanvas = null;
    let fallbackCtx = null;

    const chunks = []; // array of chunk objects

    // 6 voxel faces with outward normals and vertex winding (CCW)
    const FACE_DEFS = [
        { dir: [1, 0, 0], shade: 0.86, corners: [[1, 0, 1], [1, 0, 0], [1, 1, 0], [1, 1, 1]] }, // +X
        { dir: [-1, 0, 0], shade: 0.82, corners: [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]] }, // -X
        { dir: [0, 1, 0], shade: 1.00, corners: [[0, 1, 1], [1, 1, 1], [1, 1, 0], [0, 1, 0]] }, // +Y
        { dir: [0, -1, 0], shade: 0.65, corners: [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]] }, // -Y
        { dir: [0, 0, 1], shade: 0.92, corners: [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]] }, // +Z
        { dir: [0, 0, -1], shade: 0.78, corners: [[1, 0, 0], [0, 0, 0], [0, 1, 0], [1, 1, 0]] }  // -Z
    ];

    function buildChunkGeometry(cx, cy, cz, isLowDetail) {
        const startX = cx * CHUNK_SIZE;
        const startY = cy * CHUNK_SIZE;
        const startZ = cz * CHUNK_SIZE;

        const solidPos = [];
        const solidNorm = [];
        const solidCol = [];
        const transPos = [];
        const transNorm = [];
        const transCol = [];

        const tempColor = new THREE.Color();

        for (let x = startX; x < startX + CHUNK_SIZE; x++) {
            for (let z = startZ; z < startZ + CHUNK_SIZE; z++) {
                const surfLy = heightMap[z * WORLD_X + x];
                for (let ly = startY; ly < startY + CHUNK_SIZE; ly++) {
                    const bid = getLocalBlock(x, ly, z);
                    if (bid === BID.air || bid === BID.flower) continue;

                    // LOD optimization: for far chunks skip buried non-surface blocks
                    if (isLowDetail && ly < surfLy - 1 && bid !== BID.water) {
                        continue;
                    }

                    const type = ID_TO_NAME[bid];
                    let colorHex = BLOCK_COLORS[type] || 0x808080;
                    if (REDSTONE_BLOCKS.has(type)) {
                        const powered = isRedstonePoweredAt(x, ly + BASE_Y_OFFSET, z);
                        if (redstoneViewMode) {
                            colorHex = powered ? 0xff1e2d : 0x64748b;
                        } else if (type === "redstone_wire" || type === "redstone_repeater") {
                            colorHex = powered ? 0xff2a2a : 0x5b1f1f;
                        } else if (type === "piston") {
                            colorHex = powered ? 0xef4444 : 0x94a3b8;
                        }
                    } else if (type === "wheat" || type === "carrot" || type === "potato") {
                        const crop = findCropAt(x, ly + BASE_Y_OFFSET, z);
                        const stage = crop ? crop.stage : 0;
                        if (type === "wheat") {
                            colorHex = [0x65a30d, 0x84cc16, 0xbef264, 0xfacc15, 0xf59e0b][Math.min(4, stage)];
                        } else if (type === "carrot") {
                            colorHex = [0x4d7c0f, 0x65a30d, 0xfb923c, 0xf97316, 0xea580c][Math.min(4, stage)];
                        } else {
                            colorHex = [0x4d7c0f, 0x65a30d, 0xa3a35a, 0xd4b483, 0xb08968][Math.min(4, stage)];
                        }
                    }
                    tempColor.setHex(colorHex);
                    const isTrans = isTransparent(bid);

                    const pArr = isTrans ? transPos : solidPos;
                    const nArr = isTrans ? transNorm : solidNorm;
                    const cArr = isTrans ? transCol : solidCol;

                    for (let f = 0; f < 6; f++) {
                        const fd = FACE_DEFS[f];
                        // In LOD mode skip bottom face
                        if (isLowDetail && f === 3) continue;

                        const nx = x + fd.dir[0];
                        const nly = ly + fd.dir[1];
                        const nz = z + fd.dir[2];
                        const nBid = getLocalBlock(nx, nly, nz);

                        const showFace = isTrans
                            ? (nBid === BID.air || (nBid !== bid && isOpaque(nBid) === false))
                            : !isOpaque(nBid);
                        if (!showFace) continue;

                        const r = tempColor.r * fd.shade;
                        const g = tempColor.g * fd.shade;
                        const b = tempColor.b * fd.shade;

                        const v0 = fd.corners[0];
                        const v1 = fd.corners[1];
                        const v2 = fd.corners[2];
                        const v3 = fd.corners[3];

                        // 2 triangles (0,1,2) and (0,2,3)
                        pArr.push(
                            x + v0[0] - 0.5, ly + v0[1] - 0.5, z + v0[2] - 0.5,
                            x + v1[0] - 0.5, ly + v1[1] - 0.5, z + v1[2] - 0.5,
                            x + v2[0] - 0.5, ly + v2[1] - 0.5, z + v2[2] - 0.5,
                            x + v0[0] - 0.5, ly + v0[1] - 0.5, z + v0[2] - 0.5,
                            x + v2[0] - 0.5, ly + v2[1] - 0.5, z + v2[2] - 0.5,
                            x + v3[0] - 0.5, ly + v3[1] - 0.5, z + v3[2] - 0.5
                        );
                        for (let k = 0; k < 6; k++) {
                            nArr.push(fd.dir[0], fd.dir[1], fd.dir[2]);
                            cArr.push(r, g, b);
                        }
                    }
                }
            }
        }

        const makeGeo = (p, n, c) => {
            if (p.length === 0) return null;
            const g = new THREE.BufferGeometry();
            g.setAttribute("position", new THREE.Float32BufferAttribute(p, 3));
            g.setAttribute("normal", new THREE.Float32BufferAttribute(n, 3));
            g.setAttribute("color", new THREE.Float32BufferAttribute(c, 3));
            g.computeBoundingSphere();
            return g;
        };

        return {
            solidGeo: makeGeo(solidPos, solidNorm, solidCol),
            transGeo: makeGeo(transPos, transNorm, transCol)
        };
    }

    function rebuildChunk(chunk, forceLowDetail) {
        if (!useThree || !chunk) return;
        const low = typeof forceLowDetail === "boolean" ? forceLowDetail : chunk.isLowDetail;
        chunk.isLowDetail = low;
        chunk.dirty = false;

        if (chunk.solidMesh) {
            scene.remove(chunk.solidMesh);
            chunk.solidMesh.geometry.dispose();
            chunk.solidMesh = null;
        }
        if (chunk.transMesh) {
            scene.remove(chunk.transMesh);
            chunk.transMesh.geometry.dispose();
            chunk.transMesh = null;
        }

        const { solidGeo, transGeo } = buildChunkGeometry(chunk.cx, chunk.cy, chunk.cz, low);
        if (solidGeo) {
            chunk.solidMesh = new THREE.Mesh(solidGeo, solidChunkMat);
            scene.add(chunk.solidMesh);
        }
        if (transGeo) {
            chunk.transMesh = new THREE.Mesh(transGeo, transChunkMat);
            scene.add(chunk.transMesh);
        }
    }

    function markBlockDirty(x, ly, z) {
        if (!useThree) return;
        const cx = Math.floor(x / CHUNK_SIZE);
        const cy = Math.floor(ly / CHUNK_SIZE);
        const cz = Math.floor(z / CHUNK_SIZE);

        const markOne = (tcx, tcy, tcz) => {
            if (tcx < 0 || tcx >= CHUNKS_X || tcy < 0 || tcy >= CHUNKS_Y || tcz < 0 || tcz >= CHUNKS_Z) return;
            const c = chunks[(tcy * CHUNKS_Z + tcz) * CHUNKS_X + tcx];
            if (c) c.dirty = true;
        };

        markOne(cx, cy, cz);
        // Also refresh neighboring chunk if block lies on a boundary
        if (x % CHUNK_SIZE === 0) markOne(cx - 1, cy, cz);
        if (x % CHUNK_SIZE === CHUNK_SIZE - 1) markOne(cx + 1, cy, cz);
        if (ly % CHUNK_SIZE === 0) markOne(cx, cy - 1, cz);
        if (ly % CHUNK_SIZE === CHUNK_SIZE - 1) markOne(cx, cy + 1, cz);
        if (z % CHUNK_SIZE === 0) markOne(cx, cy, cz - 1);
        if (z % CHUNK_SIZE === CHUNK_SIZE - 1) markOne(cx, cy, cz + 1);
    }

    const BLOCK_TYPE_ALIASES = {
        grass_block: "grass",
        log: "wood",
        carrots: "carrot"
    };

    function setWorldBlock(x, wy, z, type) {
        const ly = Math.round(wy) - BASE_Y_OFFSET;
        const bx = Math.round(x);
        const bz = Math.round(z);
        if (!inLocalBounds(bx, ly, bz)) return false;
        const resolved = type ? (BLOCK_TYPE_ALIASES[type] || type) : "air";
        const bid = !resolved || resolved === "air"
            ? BID.air
            : (typeof BID[resolved] === "number" ? BID[resolved] : BID.stone);
        const changed = setLocalBlockRaw(bx, ly, bz, bid);
        if (changed) {
            markBlockDirty(bx, ly, bz);
        }
        return true;
    }

    function rebuildDirtyChunksNow() {
        if (!useThree) return;
        for (let i = 0; i < chunks.length; i++) {
            if (chunks[i].dirty) {
                rebuildChunk(chunks[i], chunks[i].isLowDetail);
            }
        }
    }

    function initThreeJsRenderer() {
        const root = document.getElementById("game-root");
        scene = new THREE.Scene();
        scene.background = new THREE.Color(0x87ceeb);
        scene.fog = new THREE.Fog(0x87ceeb, 28, 72);

        camera = new THREE.PerspectiveCamera(
            62,
            window.innerWidth / Math.max(1, window.innerHeight),
            0.2,
            140
        );

        renderer = new THREE.WebGLRenderer({ antialias: false, powerPreference: "high-performance" });
        // Mobile optimization: cap pixel ratio at 1.5
        renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.5));
        renderer.setSize(window.innerWidth, window.innerHeight);
        root.insertBefore(renderer.domElement, root.firstChild);

        frustum = new THREE.Frustum();
        projScreenMatrix = new THREE.Matrix4();

        const hemiLight = new THREE.HemisphereLight(0xffffff, 0x3b4d2b, 0.92);
        scene.add(hemiLight);

        const dirLight = new THREE.DirectionalLight(0xfff5e0, 0.8);
        dirLight.position.set(42, 60, 28);
        scene.add(dirLight);

        solidChunkMat = new THREE.MeshLambertMaterial({ vertexColors: true });
        transChunkMat = new THREE.MeshLambertMaterial({
            vertexColors: true,
            transparent: true,
            opacity: 0.72,
            depthWrite: false
        });

        // Build all 32 chunk descriptors (4x2x4)
        chunks.length = 0;
        const steveCx = Math.floor(steveState.pos.x / CHUNK_SIZE);
        const steveCz = Math.floor(steveState.pos.z / CHUNK_SIZE);
        for (let cy = 0; cy < CHUNKS_Y; cy++) {
            for (let cz = 0; cz < CHUNKS_Z; cz++) {
                for (let cx = 0; cx < CHUNKS_X; cx++) {
                    const box = new THREE.Box3(
                        new THREE.Vector3(cx * CHUNK_SIZE - 0.5, cy * CHUNK_SIZE - 0.5, cz * CHUNK_SIZE - 0.5),
                        new THREE.Vector3((cx + 1) * CHUNK_SIZE - 0.5, (cy + 1) * CHUNK_SIZE - 0.5, (cz + 1) * CHUNK_SIZE - 0.5)
                    );
                    const cDist = Math.max(Math.abs(cx - steveCx), Math.abs(cz - steveCz));
                    const chunk = {
                        cx, cy, cz,
                        centerX: cx * CHUNK_SIZE + CHUNK_SIZE / 2,
                        centerZ: cz * CHUNK_SIZE + CHUNK_SIZE / 2,
                        box,
                        solidMesh: null,
                        transMesh: null,
                        isLowDetail: cDist > 1,
                        dirty: true
                    };
                    chunks.push(chunk);
                    rebuildChunk(chunk, chunk.isLowDetail);
                }
            }
        }

        // InstancedMesh for repeated flowers (1 draw call for all flowers!)
        if (flowerPositions.length > 0 && THREE.InstancedMesh) {
            const flowerGeo = new THREE.BoxGeometry(0.24, 0.36, 0.24);
            const flowerMat = new THREE.MeshLambertMaterial({ color: 0xffd54f });
            flowerInstanced = new THREE.InstancedMesh(flowerGeo, flowerMat, flowerPositions.length);
            const dummy = new THREE.Object3D();
            const fCol = new THREE.Color();
            flowerPositions.forEach((fp, i) => {
                dummy.position.set(fp.x, fp.y - 0.32, fp.z);
                dummy.updateMatrix();
                flowerInstanced.setMatrixAt(i, dummy.matrix);
                fCol.setHex(i % 2 === 0 ? 0xffd54f : 0xff7043);
                if (flowerInstanced.setColorAt) flowerInstanced.setColorAt(i, fCol);
            });
            flowerInstanced.instanceMatrix.needsUpdate = true;
            if (flowerInstanced.instanceColor) flowerInstanced.instanceColor.needsUpdate = true;
            scene.add(flowerInstanced);
        }

        // Steve character mesh
        steveGroup = new THREE.Group();
        const skinMat = new THREE.MeshLambertMaterial({ color: 0xe0ac69 });
        const shirtMat = new THREE.MeshLambertMaterial({ color: 0x00bcd4 });
        const pantsMat = new THREE.MeshLambertMaterial({ color: 0x303f9f });

        const head = new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.5, 0.5), skinMat);
        head.position.set(0, 1.5, 0);
        const body = new THREE.Mesh(new THREE.BoxGeometry(0.55, 0.7, 0.3), shirtMat);
        body.position.set(0, 0.9, 0);
        leftArm = new THREE.Mesh(new THREE.BoxGeometry(0.2, 0.65, 0.2), skinMat);
        leftArm.position.set(-0.4, 0.9, 0);
        rightArm = new THREE.Mesh(new THREE.BoxGeometry(0.2, 0.65, 0.2), skinMat);
        rightArm.position.set(0.4, 0.9, 0);
        leftLeg = new THREE.Mesh(new THREE.BoxGeometry(0.24, 0.65, 0.26), pantsMat);
        leftLeg.position.set(-0.14, 0.25, 0);
        rightLeg = new THREE.Mesh(new THREE.BoxGeometry(0.24, 0.65, 0.26), pantsMat);
        rightLeg.position.set(0.14, 0.25, 0);
        steveGroup.add(head, body, leftArm, rightArm, leftLeg, rightLeg);
        scene.add(steveGroup);

        // Villager NPC meshes
        villagerMeshes = villagers.map(() => {
            const g = new THREE.Group();
            const robe = new THREE.Mesh(new THREE.BoxGeometry(0.52, 1.15, 0.34), new THREE.MeshLambertMaterial({ color: 0x8d6e63 }));
            robe.position.set(0, 0.6, 0);
            const vHead = new THREE.Mesh(new THREE.BoxGeometry(0.44, 0.48, 0.44), new THREE.MeshLambertMaterial({ color: 0xd7a87e }));
            vHead.position.set(0, 1.45, 0);
            g.add(robe, vHead);
            scene.add(g);
            return g;
        });

        // Zombie meshes
        const zSkin = new THREE.MeshLambertMaterial({ color: 0x4caf50 });
        const zShirt = new THREE.MeshLambertMaterial({ color: 0x009688 });
        zombieMeshes = zombies.map(() => {
            const g = new THREE.Group();
            const zHead = new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.5, 0.5), zSkin);
            zHead.position.set(0, 1.5, 0);
            const zBody = new THREE.Mesh(new THREE.BoxGeometry(0.52, 0.7, 0.28), zShirt);
            zBody.position.set(0, 0.9, 0);
            const zLegs = new THREE.Mesh(new THREE.BoxGeometry(0.48, 0.6, 0.26), pantsMat);
            zLegs.position.set(0, 0.25, 0);
            g.add(zHead, zBody, zLegs);
            scene.add(g);
            return g;
        });

        // Touch drag to orbit camera around Steve + tap to pick blueprint target
        let dragging = false;
        let lastTX = 0;
        let lastTY = 0;
        let startTX = 0;
        let startTY = 0;
        let movedDist = 0;
        const raycaster = new THREE.Raycaster();
        const ndc = new THREE.Vector2();

        function pickWorldBlockAtClient(clientX, clientY) {
            if (!renderer || !camera || !window.BlueprintEngine || !window.BlueprintEngine.isPickMode()) {
                return false;
            }
            const rect = renderer.domElement.getBoundingClientRect();
            if (rect.width <= 0 || rect.height <= 0) return false;
            ndc.x = ((clientX - rect.left) / rect.width) * 2 - 1;
            ndc.y = -((clientY - rect.top) / rect.height) * 2 + 1;
            raycaster.setFromCamera(ndc, camera);

            const targets = [];
            for (let i = 0; i < chunks.length; i++) {
                if (chunks[i].solidMesh) targets.push(chunks[i].solidMesh);
            }
            const hits = raycaster.intersectObjects(targets, false);
            if (hits.length > 0) {
                const hit = hits[0];
                // Offset slightly inside/above hit face so blueprint anchor sits cleanly on top of clicked block
                const n = hit.face ? hit.face.normal : new THREE.Vector3(0, 1, 0);
                const wx = Math.max(0, Math.min(WORLD_X - 1, Math.round(hit.point.x + n.x * 0.25)));
                const ly = Math.max(0, Math.min(WORLD_Y - 1, Math.round(hit.point.y + n.y * 0.25)));
                const wz = Math.max(0, Math.min(WORLD_Z - 1, Math.round(hit.point.z + n.z * 0.25)));
                window.BlueprintEngine.notifyPicked(wx, ly + BASE_Y_OFFSET, wz);
                return true;
            }
            // Fallback plane intersection at Steve's Y if clicking open horizon
            const groundY = Math.max(0, steveState.pos.y - BASE_Y_OFFSET);
            const plane = new THREE.Plane(new THREE.Vector3(0, 1, 0), -groundY);
            const hitPt = new THREE.Vector3();
            if (raycaster.ray.intersectPlane(plane, hitPt)) {
                const wx = Math.max(0, Math.min(WORLD_X - 1, Math.round(hitPt.x)));
                const wz = Math.max(0, Math.min(WORLD_Z - 1, Math.round(hitPt.z)));
                window.BlueprintEngine.notifyPicked(wx, getSurfaceY(wx, wz), wz);
                return true;
            }
            return false;
        }

        renderer.domElement.addEventListener("touchstart", (e) => {
            if (e.touches.length === 1) {
                dragging = true;
                lastTX = e.touches[0].clientX;
                lastTY = e.touches[0].clientY;
                startTX = lastTX;
                startTY = lastTY;
                movedDist = 0;
            }
        }, { passive: true });
        renderer.domElement.addEventListener("touchmove", (e) => {
            if (dragging && e.touches.length === 1) {
                const dx = e.touches[0].clientX - lastTX;
                const dy = e.touches[0].clientY - lastTY;
                movedDist += Math.hypot(dx, dy);
                camYaw -= dx * 0.008;
                camPitch = Math.max(0.18, Math.min(1.25, camPitch + dy * 0.006));
                lastTX = e.touches[0].clientX;
                lastTY = e.touches[0].clientY;
            }
        }, { passive: true });
        renderer.domElement.addEventListener("touchend", (e) => {
            const wasTap = dragging && movedDist < 12;
            dragging = false;
            if (wasTap && e.changedTouches && e.changedTouches.length > 0) {
                pickWorldBlockAtClient(e.changedTouches[0].clientX, e.changedTouches[0].clientY);
            }
        }, { passive: true });
        renderer.domElement.addEventListener("click", (e) => {
            pickWorldBlockAtClient(e.clientX, e.clientY);
        });

        window.addEventListener("resize", () => {
            if (!renderer || !camera) return;
            camera.aspect = window.innerWidth / Math.max(1, window.innerHeight);
            camera.updateProjectionMatrix();
            renderer.setSize(window.innerWidth, window.innerHeight);
        });
    }

    function renderIconBar(value, maxValue, fullChar, halfChar, emptyChar) {
        const clamped = Math.max(0, Math.min(maxValue, Math.round(value)));
        const fullCount = Math.floor(clamped / 2);
        const hasHalf = (clamped % 2) === 1;
        const totalIcons = Math.floor(maxValue / 2);
        let out = "";
        for (let i = 0; i < totalIcons; i++) {
            if (i < fullCount) out += fullChar;
            else if (i === fullCount && hasHalf) out += halfChar;
            else out += emptyChar;
        }
        return out;
    }

    function updateSurvivalHud() {
        const heartsEl = document.getElementById("health-hearts");
        const healthNumEl = document.getElementById("health-num");
        const hungerEl = document.getElementById("hunger-icons");
        const hungerNumEl = document.getElementById("hunger-num");
        if (heartsEl) {
            heartsEl.textContent = renderIconBar(steveState.health, steveState.maxHealth, "❤️", "💔", "🖤");
        }
        if (healthNumEl) healthNumEl.textContent = `${steveState.health}`;
        if (hungerEl) {
            hungerEl.textContent = renderIconBar(steveState.hunger, steveState.maxHunger, "🍗", "🍖", "🦴");
        }
        if (hungerNumEl) hungerNumEl.textContent = `${steveState.hunger}`;

        const pickLabel = document.getElementById("hud-pickaxe-label");
        const pickFill = document.getElementById("hud-pickaxe-fill");
        const axeLabel = document.getElementById("hud-axe-label");
        const axeFill = document.getElementById("hud-axe-fill");
        const updateToolEl = (labelEl, fillEl, name, tool) => {
            if (!labelEl || !fillEl) return;
            if (!tool) {
                labelEl.textContent = `${name}: kosong`;
                fillEl.style.width = "0%";
                fillEl.style.background = "#475569";
            } else {
                const ratio = Math.max(0, Math.min(1, tool.durability / Math.max(1, tool.maxDurability)));
                labelEl.textContent = `${name} (${tool.tier}) ${tool.durability}/${tool.maxDurability}`;
                fillEl.style.width = `${Math.round(ratio * 100)}%`;
                fillEl.style.background = ratio > 0.5 ? "#22c55e" : (ratio > 0.2 ? "#ffb800" : "#ff4d6d");
            }
        };
        updateToolEl(pickLabel, pickFill, "Pickaxe", steveState.tools.pickaxe);
        updateToolEl(axeLabel, axeFill, "Axe", steveState.tools.axe);

        const armorBadge = document.getElementById("hud-armor-badge");
        if (armorBadge) {
            const sym = (s) => {
                const p = steveState.armor[s];
                if (!p) return "-";
                return p.startsWith("diamond") ? "D" : (p.startsWith("iron") ? "I" : "L");
            };
            armorBadge.textContent = `Armor: DEF ${getTotalDefense()} (H:${sym("helmet")} C:${sym("chestplate")} L:${sym("leggings")} B:${sym("boots")})`;
        }

        const xpLabel = document.getElementById("xp-label");
        const xpFill = document.getElementById("xp-fill");
        if (xpLabel && xpFill) {
            const lvl = Math.floor(steveState.xp / 5) + 1;
            const pct = ((steveState.xp % 5) / 5) * 100;
            xpLabel.textContent = `XP ${steveState.xp} (Lv ${lvl})`;
            xpFill.style.width = `${pct}%`;
        }

        const bossHud = document.getElementById("boss-hud");
        const bossLabel = document.getElementById("boss-hud-label");
        const bossFill = document.getElementById("boss-hud-fill");
        if (bossHud && bossLabel && bossFill) {
            if (bossState.active) {
                bossHud.style.display = "block";
                const pct = Math.max(0, Math.min(100, (bossState.hp / bossState.maxHp) * 100));
                bossLabel.textContent = `${bossState.name} — ${bossState.hp}/${bossState.maxHp} (Fase ${bossState.phase})`;
                bossFill.style.width = `${pct}%`;
            } else {
                bossHud.style.display = "none";
            }
        }

        // Redstone View badge
        const rsBadge = document.getElementById("redstone-badge");
        if (rsBadge) rsBadge.style.display = redstoneViewMode ? "block" : "none";

        // Potion effect list (top-right)
        const potHud = document.getElementById("potion-hud");
        if (potHud) {
            if (!steveState.potions || steveState.potions.length === 0) {
                potHud.innerHTML = "";
            } else {
                const iconFor = (t) => t === "speed" ? "⚡" : t === "strength" ? "⚔" : t === "regeneration" ? "💗" : t === "poison" ? "☠" : "✨";
                potHud.innerHTML = steveState.potions
                    .map(p => `<div class="potion-pill">${iconFor(p.type)} ${p.type} ${Math.max(0, Math.ceil(p.duration))}s</div>`)
                    .join("");
            }
        }

        // Brewing progress
        const brewBox = document.getElementById("brewing-progress");
        const brewLabel = document.getElementById("brewing-label");
        const brewFill = document.getElementById("brewing-fill");
        if (brewBox && brewLabel && brewFill) {
            if (brewingState.active) {
                const pct = Math.max(0, Math.min(100, Math.round(brewingState.progress * 100)));
                brewBox.style.display = "block";
                brewLabel.textContent = `Brewing ${brewingState.ingredient} → ${brewingState.output} (${pct}%)`;
                brewFill.style.width = `${pct}%`;
            } else {
                brewBox.style.display = "none";
            }
        }

        // Fishing progress
        const fishBox = document.getElementById("fishing-progress");
        const fishLabel = document.getElementById("fishing-label");
        const fishFill = document.getElementById("fishing-fill");
        if (fishBox && fishLabel && fishFill) {
            if (fishingState.active) {
                const pct = Math.max(0, Math.min(100, Math.round(fishingState.progress * 100)));
                fishBox.style.display = "block";
                fishLabel.textContent = `Memancing... (${pct}%)`;
                fishFill.style.width = `${pct}%`;
            } else {
                fishBox.style.display = "none";
            }
        }

        // Nearest crop growth progress
        const cropBox = document.getElementById("crop-progress");
        const cropLabel = document.getElementById("crop-label");
        const cropFill = document.getElementById("crop-fill");
        if (cropBox && cropLabel && cropFill) {
            let nearest = null;
            let bestDist = 4.2;
            for (const c of steveState.crops) {
                const d = Math.hypot(c.pos.x - steveState.pos.x, c.pos.y - steveState.pos.y, c.pos.z - steveState.pos.z);
                if (d < bestDist) { bestDist = d; nearest = c; }
            }
            if (nearest) {
                const pct = Math.round((nearest.stage / CROP_MAX_STAGE) * 100);
                cropBox.style.display = "block";
                cropLabel.textContent = `Tanaman ${nearest.type}: tahap ${nearest.stage}/${CROP_MAX_STAGE}${nearest.stage >= CROP_MAX_STAGE ? " (SIAP PANEN)" : ""}`;
                cropFill.style.width = `${pct}%`;
            } else {
                cropBox.style.display = "none";
            }
        }
    }

    function updateSmeltingHud() {
        const box = document.getElementById("smelting-progress");
        const label = document.getElementById("smelting-label");
        const fill = document.getElementById("smelting-fill");
        if (!box || !label || !fill) return;
        if (smeltingState.active) {
            const pct = Math.max(0, Math.min(100, Math.round(smeltingState.progress * 100)));
            box.style.display = "block";
            label.textContent = `Memasak ${smeltingState.input} → ${smeltingState.output} (${pct}%)`;
            fill.style.width = `${pct}%`;
        } else {
            box.style.display = "none";
            fill.style.width = "0%";
        }
    }

    function flashDamage() {
        const el = document.getElementById("damage-flash");
        if (!el) return;
        el.style.opacity = "1";
        setTimeout(() => { el.style.opacity = "0"; }, 220);
    }

    function updateHudBadge() {
        const badge = document.getElementById("render-badge");
        if (badge) {
            const biome = getBiomeAt(steveState.pos.x, steveState.pos.z);
            if (useThree) {
                badge.textContent = `${WORLD_X}x${WORLD_Z}x${WORLD_Y} • ${biome} • ${currentFps} FPS • ${renderedChunkCount}/${TOTAL_CHUNKS} chunk`;
            } else {
                badge.textContent = `2.5D • ${WORLD_X}x${WORLD_Z}x${WORLD_Y} • ${biome}`;
            }
        }
        updateSurvivalHud();
    }

    // --- 2.5D Isometric Canvas Fallback (if Three.js unavailable) ---
    function initFallbackCanvasRenderer() {
        const root = document.getElementById("game-root");
        fallbackCanvas = document.createElement("canvas");
        fallbackCtx = fallbackCanvas.getContext("2d");
        root.insertBefore(fallbackCanvas, root.firstChild);
        const resize = () => {
            fallbackCanvas.width = window.innerWidth;
            fallbackCanvas.height = window.innerHeight;
        };
        resize();
        window.addEventListener("resize", resize);
        fallbackCanvas.addEventListener("click", (e) => {
            if (!window.BlueprintEngine || !window.BlueprintEngine.isPickMode()) return;
            const rect = fallbackCanvas.getBoundingClientRect();
            const w = rect.width;
            const h = rect.height;
            const tileW = Math.min(w, h) / 20;
            const tileH = tileW * 0.52;
            const rx = (e.clientX - rect.left) - w * 0.5;
            const ry = (e.clientY - rect.top) - h * 0.5;
            const dx = Math.round((rx / tileW + ry / tileH) * 0.5);
            const dz = Math.round((ry / tileH - rx / tileW) * 0.5);
            const bx = Math.max(0, Math.min(WORLD_X - 1, Math.round(steveState.pos.x) + dx));
            const bz = Math.max(0, Math.min(WORLD_Z - 1, Math.round(steveState.pos.z) + dz));
            window.BlueprintEngine.notifyPicked(bx, getSurfaceY(bx, bz), bz);
        });
    }

    function renderFallbackIsometric() {
        if (!fallbackCtx || !fallbackCanvas) return;
        const ctx = fallbackCtx;
        const w = fallbackCanvas.width;
        const h = fallbackCanvas.height;

        const grad = ctx.createLinearGradient(0, 0, 0, h);
        grad.addColorStop(0, "#122645");
        grad.addColorStop(1, "#070b14");
        ctx.fillStyle = grad;
        ctx.fillRect(0, 0, w, h);

        const tileW = Math.min(w, h) / 20;
        const tileH = tileW * 0.52;
        const originX = w * 0.5;
        const originY = h * 0.5;
        const camX = Math.round(steveState.pos.x);
        const camZ = Math.round(steveState.pos.z);
        const camY = Math.round(steveState.pos.y) - BASE_Y_OFFSET;

        const rad = 10;
        const entries = [];
        for (let dx = -rad; dx <= rad; dx++) {
            for (let dz = -rad; dz <= rad; dz++) {
                const bx = camX + dx;
                const bz = camZ + dz;
                if (bx < 0 || bx >= WORLD_X || bz < 0 || bz >= WORLD_Z) continue;
                const ly = Math.max(heightMap[bz * WORLD_X + bx], SEA_LEVEL_LOCAL);
                const bid = getLocalBlock(bx, ly, bz);
                if (bid === BID.air) continue;
                entries.push({ dx, dz, dy: ly - camY, type: ID_TO_NAME[bid] || "grass", depth: dx + dz });
            }
        }
        entries.sort((a, b) => a.depth - b.depth);

        for (const b of entries) {
            const sx = originX + (b.dx - b.dz) * tileW;
            const sy = originY + (b.dx + b.dz) * tileH - b.dy * tileW * 0.65;
            ctx.fillStyle = BLOCK_HEX_CSS[b.type] || "#7f8c8d";
            ctx.beginPath();
            ctx.moveTo(sx, sy - tileH);
            ctx.lineTo(sx + tileW, sy);
            ctx.lineTo(sx, sy + tileH);
            ctx.lineTo(sx - tileW, sy);
            ctx.closePath();
            ctx.fill();
            ctx.strokeStyle = "rgba(0,0,0,0.22)";
            ctx.stroke();
        }

        // Steve marker
        ctx.fillStyle = "#00bcd4";
        ctx.fillRect(originX - tileW * 0.3, originY - tileW * 0.9, tileW * 0.6, tileW * 0.8);
        ctx.fillStyle = "#e0ac69";
        ctx.fillRect(originX - tileW * 0.25, originY - tileW * 1.4, tileW * 0.5, tileW * 0.5);
        ctx.fillStyle = "#00f0ff";
        ctx.font = "bold 11px monospace";
        ctx.textAlign = "center";
        ctx.fillText(`Steve (${getBiomeAt(steveState.pos.x, steveState.pos.z)})`, originX, originY - tileW * 1.6);
    }

    function animate() {
        requestAnimationFrame(animate);

        const now = performance.now();
        const deltaMs = Math.min(200, Math.max(0, now - lastSurvivalTickTime));
        lastSurvivalTickTime = now;

        updateHunger(deltaMs);
        updateHealthRegen(deltaMs);
        checkZombieAttack(now);
        updateBoss(deltaMs);
        updateRedstone(deltaMs);
        updatePotions(deltaMs);
        updateCrops(deltaMs);

        frameCounter++;
        if (now - lastFpsSampleTime >= 1000) {
            currentFps = Math.round((frameCounter * 1000) / (now - lastFpsSampleTime));
            frameCounter = 0;
            lastFpsSampleTime = now;

            // Adaptive render distance for mid-range phones
            if (currentFps < 15 && renderDistanceChunks > 1) {
                renderDistanceChunks = Math.max(1, renderDistanceChunks - 1);
            } else if (currentFps > 26 && renderDistanceChunks < 3) {
                renderDistanceChunks++;
            }
            updateHudBadge();
        }

        if (swingTimer > 0) {
            swingTimer = Math.max(0, swingTimer - 0.1);
        }

        // Gentle idle movement for villagers
        const tSec = now * 0.001;
        for (let i = 0; i < villagers.length; i++) {
            const v = villagers[i];
            v.pos.x = v.homeX + Math.sin(tSec * 0.5 + i * 2) * 0.8;
            v.pos.z = v.homeZ + Math.cos(tSec * 0.4 + i * 1.7) * 0.6;
        }

        if (useThree && renderer && scene && camera && steveGroup) {
            const sx = steveState.pos.x;
            const sy = steveState.pos.y - BASE_Y_OFFSET;
            const sz = steveState.pos.z;

            steveGroup.position.lerp(new THREE.Vector3(sx, sy - 0.45, sz), 0.25);
            steveGroup.rotation.y = steveState.facingYaw;

            const legSwing = Math.sin(walkAnimPhase) * 0.35;
            leftLeg.rotation.x = legSwing;
            rightLeg.rotation.x = -legSwing;
            leftArm.rotation.x = -legSwing;
            rightArm.rotation.x = swingTimer > 0 ? -Math.sin(swingTimer * Math.PI * 2) * 1.2 : legSwing;

            villagerMeshes.forEach((m, i) => {
                const v = villagers[i];
                if (!v) return;
                m.position.set(v.pos.x, v.pos.y - BASE_Y_OFFSET - 0.45, v.pos.z);
            });

            if (bossMesh) {
                bossMesh.visible = bossState.active;
                if (bossState.active) {
                    const bAngle = tSec * (bossState.phase === 2 ? 1.15 : 0.7);
                    bossState.pos.x = steveState.pos.x + Math.cos(bAngle) * 5.2;
                    bossState.pos.z = steveState.pos.z + Math.sin(bAngle) * 5.2;
                    bossState.pos.y = steveState.pos.y + 3.2 + Math.sin(tSec * 2.2) * 0.8;
                    bossMesh.position.set(bossState.pos.x, bossState.pos.y - BASE_Y_OFFSET, bossState.pos.z);
                    bossMesh.lookAt(steveState.pos.x, steveState.pos.y - BASE_Y_OFFSET + 1, steveState.pos.z);
                    const flap = Math.sin(tSec * (bossState.phase === 2 ? 9 : 6)) * 0.55;
                    if (bossLeftWing) bossLeftWing.rotation.z = flap;
                    if (bossRightWing) bossRightWing.rotation.z = -flap;
                }
            }

            zombieMeshes.forEach((m, i) => {
                const z = zombies[i];
                if (!z) return;
                m.visible = z.health > 0;
                if (m.visible) {
                    m.position.set(z.pos.x, z.pos.y - BASE_Y_OFFSET - 0.45, z.pos.z);
                }
            });

            // Spin and gently bob dropped items
            for (let i = 0; i < dropItems.length; i++) {
                const d = dropItems[i];
                if (d.mesh) {
                    d.mesh.rotation.y += 0.05;
                    d.mesh.position.y = (d.baseY - BASE_Y_OFFSET) + Math.sin(tSec * 3.5 + d.id) * 0.14;
                }
            }

            // Third-person orbit camera following Steve
            const offsetX = Math.sin(camYaw) * Math.cos(camPitch) * camDistance;
            const offsetY = Math.sin(camPitch) * camDistance + 1.5;
            const offsetZ = Math.cos(camYaw) * Math.cos(camPitch) * camDistance;
            const targetCamPos = new THREE.Vector3(sx + offsetX, sy + offsetY, sz + offsetZ);
            camera.position.lerp(targetCamPos, 0.14);
            camera.lookAt(sx, sy + 0.9, sz);
            camera.updateMatrixWorld();

            // Frustum culling + LOD + dirty chunk rebuild (capped to 2 rebuilds/frame for smoothness)
            projScreenMatrix.multiplyMatrices(camera.projectionMatrix, camera.matrixWorldInverse);
            frustum.setFromProjectionMatrix(projScreenMatrix);

            const steveCx = Math.floor(sx / CHUNK_SIZE);
            const steveCz = Math.floor(sz / CHUNK_SIZE);
            let rebuildBudget = 2;
            let visibleCount = 0;

            for (let i = 0; i < chunks.length; i++) {
                const c = chunks[i];
                const chunkDist = Math.max(Math.abs(c.cx - steveCx), Math.abs(c.cz - steveCz));
                const inRange = chunkDist <= renderDistanceChunks;
                const wantLow = chunkDist > 1;

                if (inRange && (c.dirty || c.isLowDetail !== wantLow) && rebuildBudget > 0) {
                    rebuildChunk(c, wantLow);
                    rebuildBudget--;
                }

                const inFrustum = inRange && frustum.intersectsBox(c.box);
                if (c.solidMesh) c.solidMesh.visible = inFrustum;
                if (c.transMesh) c.transMesh.visible = inFrustum;
                if (inFrustum) visibleCount++;
            }
            renderedChunkCount = visibleCount;

            renderer.render(scene, camera);
        } else {
            renderFallbackIsometric();
        }

        pickupNearbyDrops();
    }

    // =========================================================================
    // Game Actions (AI, Skills, Manual, Teleport)
    // =========================================================================
    // =========================================================================
    // Survival Mechanics: Hunger, Health Regen, Damage, Respawn, Eat Food
    // =========================================================================
    function playEatSound() {
        const ctx = ensureAudioContext();
        if (!ctx) return;
        try {
            const now = ctx.currentTime;
            for (let i = 0; i < 2; i++) {
                const osc = ctx.createOscillator();
                const gain = ctx.createGain();
                osc.type = "triangle";
                osc.frequency.setValueAtTime(240 + i * 70, now + i * 0.08);
                osc.frequency.exponentialRampToValueAtTime(140, now + i * 0.08 + 0.06);
                gain.gain.setValueAtTime(0.11, now + i * 0.08);
                gain.gain.exponentialRampToValueAtTime(0.001, now + i * 0.08 + 0.07);
                osc.connect(gain);
                gain.connect(ctx.destination);
                osc.start(now + i * 0.08);
                osc.stop(now + i * 0.08 + 0.08);
            }
        } catch (_e) {}
    }

    function playHurtSound() {
        const ctx = ensureAudioContext();
        if (!ctx) return;
        try {
            const now = ctx.currentTime;
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = "sawtooth";
            osc.frequency.setValueAtTime(210, now);
            osc.frequency.exponentialRampToValueAtTime(95, now + 0.16);
            gain.gain.setValueAtTime(0.16, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.18);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.19);
        } catch (_e) {}
    }

    function playSmeltSound() {
        const ctx = ensureAudioContext();
        if (!ctx) return;
        try {
            const now = ctx.currentTime;
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = "sine";
            osc.frequency.setValueAtTime(340, now);
            osc.frequency.exponentialRampToValueAtTime(520, now + 0.14);
            gain.gain.setValueAtTime(0.08, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.16);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.17);
        } catch (_e) {}
    }

    function updateHunger(deltaTimeMs) {
        const now = performance.now();
        const isAction = miningState.active || (now - lastCombatTimeMs < 2500);
        const isWalking = (now - lastMoveTimeMs < 2000);

        const drainIntervalMs = isAction ? 10000 : (isWalking ? 15000 : 30000);
        hungerDrainAccumMs += deltaTimeMs;

        if (hungerDrainAccumMs >= drainIntervalMs) {
            hungerDrainAccumMs -= drainIntervalMs;
            if (steveState.hunger > 0) {
                if (steveState.saturation > 0) {
                    steveState.saturation = Math.max(0, steveState.saturation - 1);
                } else {
                    steveState.hunger = Math.max(0, steveState.hunger - 1);
                    if (steveState.hunger === 0) {
                        lastActionSummary = "Kelaparan! Makan dulu sebelum menambang/bertarung.";
                    } else if (steveState.hunger === 5) {
                        lastActionSummary = "Lapar! Kecepatan Steve turun -30%.";
                    }
                    updateSurvivalHud();
                    pushStateToHost();
                }
            }
        }
    }

    function updateHealthRegen(deltaTimeMs) {
        if (steveState.hunger > 15 && steveState.health < steveState.maxHealth && steveState.health > 0) {
            starvationDamageAccumMs = 0;
            healthRegenAccumMs += deltaTimeMs;
            if (healthRegenAccumMs >= 10000) {
                healthRegenAccumMs -= 10000;
                steveState.health = Math.min(steveState.maxHealth, steveState.health + 1);
                updateSurvivalHud();
                pushStateToHost();
            }
        } else if (steveState.hunger === 0 && steveState.health > 0) {
            healthRegenAccumMs = 0;
            starvationDamageAccumMs += deltaTimeMs;
            if (starvationDamageAccumMs >= 10000) {
                starvationDamageAccumMs -= 10000;
                takeDamage(1, "Kelaparan");
            }
        } else {
            healthRegenAccumMs = 0;
            starvationDamageAccumMs = 0;
        }
    }

    function checkZombieAttack(nowMs) {
        if (nowMs - lastZombieHitTimeMs < 3500) return;
        for (let i = 0; i < zombies.length; i++) {
            const z = zombies[i];
            if (z.health <= 0) continue;
            const d = Math.hypot(
                z.pos.x - steveState.pos.x,
                z.pos.y - steveState.pos.y,
                z.pos.z - steveState.pos.z
            );
            if (d < 2.2) {
                lastZombieHitTimeMs = nowMs;
                takeDamage(2, "Serangan Zombie");
                break;
            }
        }
    }

    function takeDamage(amount, reason) {
        const raw = Math.max(0, Math.round(amount || 0));
        if (raw <= 0 || steveState.health <= 0) return { success: false, health: steveState.health };
        if (bossState.active && performance.now() < bossState.dodgeUntilMs && String(reason || "").includes("Dragon")) {
            lastActionSummary = "Steve berhasil dodge serangan Ender Dragon!";
            pushStateToHost();
            return { success: true, damage: 0, dodged: true, health: steveState.health };
        }
        const defense = getTotalDefense();
        const reduced = Math.max(0, raw - defense);

        // Damage durability on equipped armor pieces (respecting Unbreaking)
        const unbArmor = getEnchantLevel("armor", "Unbreaking");
        const skipProb = unbArmor > 0 ? (1 - 1 / (1 + unbArmor * 0.5)) : 0;
        let armorBrokenMsg = "";
        for (const slot of ARMOR_SLOTS) {
            if (!steveState.armor[slot]) continue;
            if (Math.random() < skipProb) continue;
            steveState.armorDurability[slot] = Math.max(0, (steveState.armorDurability[slot] || 0) - 1);
            if (steveState.armorDurability[slot] === 0) {
                const oldName = steveState.armor[slot];
                steveState.armor[slot] = null;
                playBreakToolSound();
                armorBrokenMsg += ` • Armor ${oldName} rusak!`;
            }
        }

        if (reduced > 0) {
            steveState.health = Math.max(0, steveState.health - reduced);
            playHurtSound();
            flashDamage();
        }
        const cause = reason ? ` (${reason})` : "";
        const defNote = defense > 0 ? ` [raw ${raw} - DEF ${defense}]` : "";
        lastActionSummary = `Steve terkena ${reduced} damage${cause}${defNote} — HP ${steveState.health}/${steveState.maxHealth}${armorBrokenMsg}`;
        updateSurvivalHud();
        if (steveState.health === 0) {
            respawn();
        } else {
            pushStateToHost();
        }
        return { success: true, damage: reduced, rawDamage: raw, defense: defense, health: steveState.health };
    }

    function respawn() {
        // Lose 50% of inventory & food on death
        for (const key of Object.keys(steveState.inventory)) {
            steveState.inventory[key] = Math.floor((steveState.inventory[key] || 0) * 0.5);
        }
        for (const key of Object.keys(steveState.food)) {
            steveState.food[key] = Math.floor((steveState.food[key] || 0) * 0.5);
        }
        steveState.pos.x = WORLD_SPAWN.x;
        steveState.pos.y = WORLD_SPAWN.y;
        steveState.pos.z = WORLD_SPAWN.z;
        steveState.health = steveState.maxHealth;
        steveState.hunger = steveState.maxHunger;
        steveState.saturation = 5;
        hungerDrainAccumMs = 0;
        healthRegenAccumMs = 0;
        starvationDamageAccumMs = 0;
        lastActionSummary = "Steve mati! Respawn di spawn (50% inventory hilang).";
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, respawned: true, pos: getStevePos() };
    }

    function eatFood(foodType) {
        let chosen = String(foodType || "auto").toLowerCase().trim();
        if (!chosen || chosen === "auto") {
            const priority = ["cooked_meat", "bread", "apple", "raw_meat"];
            chosen = priority.find(k => (steveState.food[k] || 0) > 0) || "";
        }
        if (!chosen || !FOOD_HUNGER_VALUES[chosen]) {
            return { success: false, ok: false, error: "Tidak ada makanan di inventory", msg: "Tidak ada makanan di inventory" };
        }
        if ((steveState.food[chosen] || 0) <= 0) {
            return { success: false, ok: false, error: `Stok ${chosen} habis`, msg: `Stok ${chosen} habis` };
        }
        if (steveState.hunger >= steveState.maxHunger) {
            return { success: false, ok: false, error: "Steve sudah kenyang penuh (20/20)", msg: "Steve sudah kenyang penuh" };
        }
        steveState.food[chosen] -= 1;
        const gain = FOOD_HUNGER_VALUES[chosen];
        steveState.hunger = Math.min(steveState.maxHunger, steveState.hunger + gain);
        steveState.saturation = Math.min(10, steveState.saturation + Math.round(gain * 0.5));
        playEatSound();
        const msg = `Makan ${chosen} (+${gain} hunger) → ${steveState.hunger}/${steveState.maxHunger}`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, food: chosen, gain: gain, hunger: steveState.hunger, msg: msg };
    }

    function moveSteveTo(tx, ty, tz) {
        const prevY = steveState.pos.y;
        const nx = Math.max(0, Math.min(WORLD_X - 1, Math.round(tx)));
        const nz = Math.max(0, Math.min(WORLD_Z - 1, Math.round(tz)));
        const dx = nx - steveState.pos.x;
        const dz = nz - steveState.pos.z;
        if (dx !== 0 || dz !== 0) {
            steveState.facingYaw = Math.atan2(dx, dz);
            lastMoveTimeMs = performance.now();
        }
        const computedY = (typeof ty === "number" && !isNaN(ty)) ? Math.round(ty) : getSurfaceY(nx, nz);
        const safeY = Math.max(BASE_Y_OFFSET + 1, Math.min(BASE_Y_OFFSET + WORLD_Y - 1, computedY));
        steveState.pos.x = nx;
        steveState.pos.y = safeY;
        steveState.pos.z = nz;
        const speedBoost = hasActivePotion("speed") ? 1.2 : 1.0;
        walkAnimPhase += (steveState.hunger < 6 ? 0.75 : 1.2) * speedBoost;

        // Fall damage when dropping more than 3 blocks
        const fallDist = prevY - safeY;
        if (fallDist > 3) {
            takeDamage(fallDist - 3, `Jatuh ${fallDist} blok`);
        }
    }

    // =========================================================================
    // Minecraft-style Mining Mechanics (Audio, Tool Req, Durability, Drops, Progress)
    // =========================================================================
    function ensureAudioContext() {
        try {
            const Ctx = window.AudioContext || window.webkitAudioContext;
            if (!Ctx) return null;
            if (!audioCtx) audioCtx = new Ctx();
            if (audioCtx.state === "suspended") {
                audioCtx.resume().catch(function () {});
            }
            return audioCtx;
        } catch (_e) {
            return null;
        }
    }

    function playMiningSound(blockType, isBreak) {
        const ctx = ensureAudioContext();
        if (!ctx) return;
        try {
            const now = ctx.currentTime;
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.connect(gain);
            gain.connect(ctx.destination);

            if (blockType === "wood" || blockType === "planks") {
                osc.type = "triangle";
                osc.frequency.setValueAtTime(isBreak ? 115 : 155, now);
                osc.frequency.exponentialRampToValueAtTime(isBreak ? 58 : 92, now + (isBreak ? 0.14 : 0.08));
                gain.gain.setValueAtTime(isBreak ? 0.18 : 0.10, now);
                gain.gain.exponentialRampToValueAtTime(0.001, now + (isBreak ? 0.16 : 0.09));
                osc.start(now);
                osc.stop(now + (isBreak ? 0.17 : 0.10));
            } else if (blockType === "iron_ore" || blockType === "diamond_ore") {
                osc.type = isBreak ? "sine" : "triangle";
                const baseFreq = blockType === "diamond_ore" ? 940 : 680;
                osc.frequency.setValueAtTime(baseFreq, now);
                osc.frequency.exponentialRampToValueAtTime(isBreak ? baseFreq * 1.45 : baseFreq * 0.72, now + (isBreak ? 0.18 : 0.08));
                gain.gain.setValueAtTime(isBreak ? 0.16 : 0.09, now);
                gain.gain.exponentialRampToValueAtTime(0.001, now + (isBreak ? 0.20 : 0.09));
                osc.start(now);
                osc.stop(now + (isBreak ? 0.21 : 0.10));
            } else if (blockType === "stone" || blockType === "coal_ore") {
                osc.type = "square";
                osc.frequency.setValueAtTime(isBreak ? 280 : 410, now);
                osc.frequency.exponentialRampToValueAtTime(isBreak ? 120 : 210, now + (isBreak ? 0.12 : 0.07));
                gain.gain.setValueAtTime(isBreak ? 0.11 : 0.06, now);
                gain.gain.exponentialRampToValueAtTime(0.001, now + (isBreak ? 0.13 : 0.08));
                osc.start(now);
                osc.stop(now + (isBreak ? 0.14 : 0.09));
            } else {
                osc.type = "sine";
                osc.frequency.setValueAtTime(isBreak ? 140 : 180, now);
                osc.frequency.exponentialRampToValueAtTime(75, now + 0.09);
                gain.gain.setValueAtTime(isBreak ? 0.13 : 0.08, now);
                gain.gain.exponentialRampToValueAtTime(0.001, now + 0.10);
                osc.start(now);
                osc.stop(now + 0.11);
            }
        } catch (_e) {}
    }

    function playBreakToolSound() {
        const ctx = ensureAudioContext();
        if (!ctx) return;
        try {
            const now = ctx.currentTime;
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = "sawtooth";
            osc.frequency.setValueAtTime(320, now);
            osc.frequency.exponentialRampToValueAtTime(65, now + 0.26);
            gain.gain.setValueAtTime(0.18, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.28);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.29);
        } catch (_e) {}
    }

    function playPickupSound() {
        const ctx = ensureAudioContext();
        if (!ctx) return;
        try {
            const now = ctx.currentTime;
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = "sine";
            osc.frequency.setValueAtTime(520, now);
            osc.frequency.exponentialRampToValueAtTime(880, now + 0.09);
            gain.gain.setValueAtTime(0.09, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.10);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.11);
        } catch (_e) {}
    }

    function hasTier(tool, minTier) {
        if (!tool || !tool.tier) return false;
        return (TOOL_TIERS[tool.tier] || 0) >= (TOOL_TIERS[minTier] || 0);
    }

    function checkToolRequirement(blockType) {
        const pickaxe = steveState.tools.pickaxe;
        const axe = steveState.tools.axe;

        if (blockType === "wood" || blockType === "planks") {
            return {
                ok: true,
                toolKey: axe ? "axe" : null,
                toolLabel: axe ? `${axe.tier}_axe` : "tangan kosong"
            };
        }
        if (blockType === "stone" || blockType === "coal_ore") {
            if (!hasTier(pickaxe, "wooden")) {
                return {
                    ok: false,
                    error: "Need better tool",
                    detail: `Butuh minimal wooden_pickaxe untuk menambang ${blockType}`
                };
            }
            return { ok: true, toolKey: "pickaxe", toolLabel: `${pickaxe.tier}_pickaxe` };
        }
        if (blockType === "iron_ore") {
            if (!hasTier(pickaxe, "stone")) {
                return {
                    ok: false,
                    error: "Need better tool",
                    detail: "Butuh minimal stone_pickaxe untuk menambang iron_ore"
                };
            }
            return { ok: true, toolKey: "pickaxe", toolLabel: `${pickaxe.tier}_pickaxe` };
        }
        if (blockType === "diamond_ore") {
            if (!hasTier(pickaxe, "iron")) {
                return {
                    ok: false,
                    error: "Need better tool",
                    detail: "Butuh minimal iron_pickaxe untuk menambang diamond_ore"
                };
            }
            return { ok: true, toolKey: "pickaxe", toolLabel: `${pickaxe.tier}_pickaxe` };
        }
        return { ok: true, toolKey: null, toolLabel: "tangan kosong" };
    }

    function getMiningDurationMs(blockType) {
        const pickaxe = steveState.tools.pickaxe;
        const axe = steveState.tools.axe;
        let base = 800;

        if (blockType === "wood") {
            if (axe && axe.tier === "iron") base = 350;
            else if (axe && axe.tier === "stone") base = 500;
            else if (axe && axe.tier === "wooden") base = 750;
            else base = 1500;
        } else if (blockType === "planks") {
            if (axe && axe.tier === "iron") base = 250;
            else if (axe && axe.tier === "stone") base = 350;
            else if (axe && axe.tier === "wooden") base = 450;
            else base = 900;
        } else if (blockType === "stone" || blockType === "coal_ore") {
            if (pickaxe && pickaxe.tier === "iron") base = 700;
            else if (pickaxe && pickaxe.tier === "stone") base = 1000;
            else if (pickaxe && pickaxe.tier === "wooden") base = 1500;
            else base = 3000;
        } else if (blockType === "iron_ore") {
            if (pickaxe && pickaxe.tier === "iron") base = 1200;
            else if (pickaxe && pickaxe.tier === "stone") base = 2000;
            else base = 3500;
        } else if (blockType === "diamond_ore") {
            if (pickaxe && pickaxe.tier === "iron") base = 2500;
            else base = 4500;
        } else if (blockType === "leaves") {
            base = 300;
        } else if (blockType === "dirt" || blockType === "grass" || blockType === "sand" || blockType === "snow") {
            base = 550;
        }

        // Apply Efficiency enchantment (+20% speed per level)
        const effLevel = getEnchantLevel("pickaxe", "Efficiency");
        if (effLevel > 0) {
            base = Math.max(180, Math.round(base / (1 + effLevel * 0.2)));
        }
        return base;
    }

    function updateMiningHud() {
        const box = document.getElementById("mining-progress");
        const label = document.getElementById("mining-label");
        const fill = document.getElementById("mining-fill");
        if (!box || !label || !fill) return;
        if (miningState.active) {
            const pct = Math.max(0, Math.min(100, Math.round(miningState.progress * 100)));
            box.style.display = "block";
            label.textContent = `Menambang ${miningState.blockType} (${pct}%) • ${miningState.toolUsed}`;
            fill.style.width = `${pct}%`;
        } else {
            box.style.display = "none";
            fill.style.width = "0%";
        }
    }

    function spawnDropItem(type, x, y, z) {
        const drop = {
            id: nextDropId++,
            type: type,
            pos: { x: x, y: y, z: z },
            baseY: y + 0.35,
            mesh: null,
            createdAt: performance.now()
        };
        if (useThree && scene && typeof window.THREE !== "undefined") {
            try {
                const geo = new THREE.BoxGeometry(0.32, 0.32, 0.32);
                const mat = new THREE.MeshStandardMaterial({
                    color: BLOCK_COLORS[type] || "#cccccc",
                    roughness: 0.5,
                    metalness: (type === "iron_ore" || type === "diamond_ore") ? 0.55 : 0.1
                });
                const mesh = new THREE.Mesh(geo, mat);
                mesh.position.set(x, drop.baseY - BASE_Y_OFFSET, z);
                scene.add(mesh);
                drop.mesh = mesh;
            } catch (_e) {}
        }
        dropItems.push(drop);
        return drop;
    }

    function pickupNearbyDrops() {
        let picked = 0;
        for (let i = dropItems.length - 1; i >= 0; i--) {
            const d = dropItems[i];
            const dist = Math.hypot(
                d.pos.x - steveState.pos.x,
                d.pos.y - steveState.pos.y,
                d.pos.z - steveState.pos.z
            );
            if (dist < 2.2) {
                steveState.inventory[d.type] = (steveState.inventory[d.type] || 0) + 1;
                if (d.mesh && scene) {
                    scene.remove(d.mesh);
                    if (d.mesh.geometry) d.mesh.geometry.dispose();
                    if (d.mesh.material) d.mesh.material.dispose();
                }
                dropItems.splice(i, 1);
                picked++;
            }
        }
        if (picked > 0) {
            playPickupSound();
            pushStateToHost();
        }
        return picked;
    }

    function consumeToolDurability(toolKey) {
        if (!toolKey || !steveState.tools[toolKey]) return null;
        const unb = getEnchantLevel("pickaxe", "Unbreaking");
        if (unb > 0 && Math.random() < (1 - 1 / (1 + unb * 0.5))) {
            return null;
        }
        const tool = steveState.tools[toolKey];
        tool.durability = Math.max(0, tool.durability - 1);
        if (tool.durability === 0) {
            const label = toolKey === "pickaxe" ? "Pickaxe rusak!" : "Axe rusak!";
            steveState.tools[toolKey] = null;
            playBreakToolSound();
            return label;
        }
        return null;
    }

    function sleepMs(ms) {
        return new Promise((resolve) => setTimeout(resolve, ms));
    }

    async function mineBlockWithTime(pos, customDurationMs) {
        if (miningState.active) {
            return { success: false, ok: false, error: "Sedang menambang blok lain", msg: "Sedang menambang blok lain" };
        }

        const p = pos ? normPos(pos) : { x: steveState.pos.x + 1, y: steveState.pos.y, z: steveState.pos.z };
        let bx = Math.round(p.x);
        let by = Math.round(p.y);
        let bz = Math.round(p.z);
        let targetType = getBlockType(bx, by, bz);

        if (!targetType || targetType === "water" || targetType === "flower") {
            const nearby = getNearbyBlocks(3, 8).filter(b => b.type !== "water" && b.type !== "flower");
            if (nearby.length > 0) {
                targetType = nearby[0].type;
                bx = nearby[0].pos.x;
                by = nearby[0].pos.y;
                bz = nearby[0].pos.z;
            }
        }

        if (!targetType) {
            const msg = "Tidak ada blok yang bisa ditambang di sekitar";
            lastActionSummary = msg;
            pushStateToHost();
            return { success: false, ok: false, error: msg, msg: msg };
        }

        if (steveState.hunger <= 0) {
            const msg = "Terlalu lapar (0/20)! Makan dulu sebelum menambang.";
            lastActionSummary = msg;
            pushStateToHost();
            return { success: false, ok: false, error: msg, msg: msg };
        }
        lastCombatTimeMs = performance.now();

        const req = checkToolRequirement(targetType);
        if (!req.ok) {
            lastActionSummary = req.detail;
            pushStateToHost();
            return { success: false, ok: false, error: req.error, msg: req.detail };
        }

        const durationMs = typeof customDurationMs === "number" && customDurationMs > 0
            ? customDurationMs
            : getMiningDurationMs(targetType);

        miningState.active = true;
        miningState.blockType = targetType;
        miningState.progress = 0;
        miningState.durationMs = durationMs;
        miningState.toolUsed = req.toolLabel;
        miningState.pos = { x: bx, y: by, z: bz };
        updateMiningHud();
        pushStateToHost();

        const startTime = performance.now();
        let lastSoundTime = 0;
        let lastPushTime = 0;

        try {
            while (true) {
                const elapsed = performance.now() - startTime;
                const progress = Math.min(1, elapsed / durationMs);
                miningState.progress = progress;
                swingTimer = 0.85;
                updateMiningHud();

                if (elapsed - lastSoundTime >= 350) {
                    playMiningSound(targetType, false);
                    lastSoundTime = elapsed;
                }
                if (elapsed - lastPushTime >= 180) {
                    pushStateToHost();
                    lastPushTime = elapsed;
                }
                if (elapsed >= durationMs) break;
                await sleepMs(50);
            }

            setWorldBlock(bx, by, bz, null);
            playMiningSound(targetType, true);
            const brokenMsg = consumeToolDurability(req.toolKey);
            const drop = spawnDropItem(targetType, bx, by, bz);

            // Bonus apple drop from leaves (35% chance) + XP from ores
            let bonusApple = false;
            if (targetType === "leaves" && Math.random() < 0.35) {
                steveState.food.apple = (steveState.food.apple || 0) + 1;
                bonusApple = true;
            }
            let xpGain = 0;
            if (targetType === "coal_ore") xpGain = 1;
            else if (targetType === "iron_ore") xpGain = 2;
            else if (targetType === "diamond_ore") {
                xpGain = 4;
                steveState.inventory.diamond = (steveState.inventory.diamond || 0) + 1;
                steveState.inventory.lapis_lazuli = (steveState.inventory.lapis_lazuli || 0) + 1;
            }
            if (xpGain > 0) gainXP(xpGain);

            miningState.active = false;
            miningState.progress = 1;
            updateMiningHud();

            // Allow immediate pickup when Steve is within reach (< 2.2)
            const picked = pickupNearbyDrops();
            const durInfo = (req.toolKey && steveState.tools[req.toolKey])
                ? ` [${steveState.tools[req.toolKey].durability}/${steveState.tools[req.toolKey].maxDurability}]`
                : "";
            const appleSuffix = (bonusApple ? " (+1 apple!)" : "") + (xpGain > 0 ? ` (+${xpGain} XP)` : "");
            const baseMsg = picked > 0
                ? `Menambang ${targetType} (${req.toolLabel}${durInfo}) +1 masuk inventory${appleSuffix}`
                : `Menambang ${targetType} (${req.toolLabel}${durInfo}) — item jatuh di (${bx},${by},${bz})${appleSuffix}`;
            const finalMsg = brokenMsg ? `${baseMsg} • ${brokenMsg}` : baseMsg;
            lastActionSummary = finalMsg;
            updateSurvivalHud();
            pushStateToHost();
            updateHudBadge();

            return {
                success: true,
                ok: true,
                block: targetType,
                toolUsed: req.toolLabel,
                toolBroken: brokenMsg,
                durationMs: durationMs,
                dropped: drop.pos,
                pickedUp: picked > 0,
                msg: finalMsg
            };
        } finally {
            if (miningState.active) {
                miningState.active = false;
                miningState.progress = 0;
                updateMiningHud();
                pushStateToHost();
            }
        }
    }

    function mineAt(x, y, z) {
        return mineBlockWithTime({ x: x, y: y, z: z });
    }

    function placeAt(blockType, x, y, z) {
        const normalized = String(blockType || "wood").toLowerCase().trim();
        const type = BLOCK_COLORS[normalized] ? normalized : "wood";
        const bx = Math.max(0, Math.min(WORLD_X - 1, Math.round(x)));
        const by = Math.max(BASE_Y_OFFSET + 1, Math.min(BASE_Y_OFFSET + WORLD_Y - 1, Math.round(y)));
        const bz = Math.max(0, Math.min(WORLD_Z - 1, Math.round(z)));

        if ((steveState.inventory[type] || 0) <= 0) {
            if ((steveState.inventory.wood || 0) > 0 && normalized === "planks") {
                steveState.inventory.wood -= 1;
            } else {
                return { ok: false, msg: `Stok ${type} di inventory habis` };
            }
        } else {
            steveState.inventory[type] -= 1;
        }

        setWorldBlock(bx, by, bz, type);
        if (type === "furnace") {
            furnaceDurabilityMap[stationKey(bx, by, bz)] = FURNACE_MAX_DURABILITY;
        }
        swingTimer = 1.0;
        return { ok: true, msg: `Menaruh ${type} di (${bx},${by},${bz})` };
    }

    function equipCraftedTool(item) {
        const tiers = ["wooden", "stone", "iron"];
        for (const tier of tiers) {
            if (item === `${tier}_pickaxe`) {
                const maxD = TOOL_MAX_DURABILITY[tier];
                steveState.tools.pickaxe = { tier: tier, durability: maxD, maxDurability: maxD };
                return true;
            }
            if (item === `${tier}_axe`) {
                const maxD = TOOL_MAX_DURABILITY[tier];
                steveState.tools.axe = { tier: tier, durability: maxD, maxDurability: maxD };
                return true;
            }
            if (item === `${tier}_hoe`) {
                const maxD = TOOL_MAX_DURABILITY[tier];
                steveState.tools.hoe = { tier: tier, durability: maxD, maxDurability: maxD };
                return true;
            }
        }
        if (item === "hoe") {
            steveState.tools.hoe = { tier: "wooden", durability: TOOL_MAX_DURABILITY.wooden, maxDurability: TOOL_MAX_DURABILITY.wooden };
            return true;
        }
        if (item === "fishing_rod") {
            steveState.fishingRod = { tier: "wooden", durability: 64, maxDurability: 64 };
            return true;
        }
        return false;
    }

    function resolveFuelItem(preferredFuel) {
        const clean = String(preferredFuel || "").toLowerCase().trim();
        const normalized = clean === "coal" ? "coal_ore" : clean;
        if (normalized && (steveState.inventory[normalized] || 0) > 0) {
            return normalized;
        }
        if ((steveState.inventory.coal_ore || 0) > 0) return "coal_ore";
        if ((steveState.inventory.charcoal || 0) > 0) return "charcoal";
        if ((steveState.inventory.wood || 0) > 0) return "wood";
        return null;
    }

    function craftItem(itemName, requireTableCheck) {
        const item = String(itemName || "planks").toLowerCase().trim();
        const recipe = RECIPES[item];
        if (!recipe) {
            return { ok: false, success: false, msg: `Resep ${item} tidak dikenal` };
        }
        if (requireTableCheck && TABLE_ONLY_RECIPES.has(item)) {
            const table = findNearestStation("crafting_table", 2.1);
            if (!table) {
                return {
                    ok: false,
                    success: false,
                    error: "Butuh crafting_table di dekat Steve (< 2 blok)",
                    msg: `Resep ${item} butuh crafting_table di dekat Steve (< 2 blok)`
                };
            }
        }
        for (const [mat, count] of Object.entries(recipe)) {
            if ((steveState.inventory[mat] || 0) < count) {
                return { ok: false, success: false, msg: `Bahan kurang untuk craft ${item} (butuh ${mat}:${count})` };
            }
        }
        for (const [mat, count] of Object.entries(recipe)) {
            steveState.inventory[mat] -= count;
        }
        const qty = (item === "planks" || item === "stick" || item === "torch") ? 4 : 1;
        if (FOOD_HUNGER_VALUES[item]) {
            steveState.food[item] = (steveState.food[item] || 0) + qty;
        } else {
            steveState.inventory[item] = (steveState.inventory[item] || 0) + qty;
        }
        const equipped = equipCraftedTool(item);
        swingTimer = 1.0;
        const msg = equipped ? `Craft ${item} (+${qty}) & dipasang!` : `Craft ${item} (+${qty}) berhasil`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { ok: true, success: true, item: item, qty: qty, msg: msg };
    }

    function craftAtTable(recipeName) {
        const table = findNearestStation("crafting_table", 2.1);
        if (!table) {
            const msg = "Tidak ada crafting_table di dekat Steve (< 2 blok)";
            lastActionSummary = msg;
            pushStateToHost();
            return { success: false, ok: false, error: msg, msg: msg };
        }
        return craftItem(recipeName, true);
    }

    function craftFromGrid(gridCountsJson) {
        let counts = {};
        try {
            counts = typeof gridCountsJson === "string" ? JSON.parse(gridCountsJson) : (gridCountsJson || {});
        } catch (_e) {
            return { success: false, msg: "Format grid crafting tidak valid" };
        }
        const nonZero = {};
        for (const [k, v] of Object.entries(counts)) {
            const n = Math.floor(Number(v) || 0);
            if (n > 0) nonZero[k] = n;
        }
        const keys = Object.keys(nonZero);
        if (keys.length === 0) {
            return { success: false, msg: "Grid crafting masih kosong" };
        }
        const nearTable = findNearestStation("crafting_table", 2.1) != null;
        for (const [recipeName, recipe] of Object.entries(RECIPES)) {
            const rKeys = Object.keys(recipe);
            if (rKeys.length !== keys.length) continue;
            const match = rKeys.every(k => nonZero[k] === recipe[k]);
            if (match) {
                if (TABLE_ONLY_RECIPES.has(recipeName) && !nearTable) {
                    return { success: false, msg: `Resep ${recipeName} butuh crafting_table di dekat Steve (< 2 blok)` };
                }
                return craftItem(recipeName, TABLE_ONLY_RECIPES.has(recipeName));
            }
        }
        return { success: false, msg: "Kombinasi bahan tidak cocok dengan resep manapun" };
    }

    async function smeltInFurnace(inputItem, fuelItem, customDurationMs) {
        if (smeltingState.active) {
            return { success: false, ok: false, error: "Furnace sedang memasak item lain", msg: "Furnace sedang memasak" };
        }
        const furnace = findNearestStation("furnace", 2.1);
        if (!furnace) {
            const msg = "Tidak ada furnace di dekat Steve (< 2 blok)";
            lastActionSummary = msg;
            pushStateToHost();
            return { success: false, ok: false, error: msg, msg: msg };
        }
        const fKey = stationKey(furnace.x, furnace.y, furnace.z);
        if (furnaceDurabilityMap[fKey] == null) {
            furnaceDurabilityMap[fKey] = FURNACE_MAX_DURABILITY;
        }
        if (furnaceDurabilityMap[fKey] <= 0) {
            setWorldBlock(furnace.x, furnace.y, furnace.z, null);
            playBreakToolSound();
            return { success: false, ok: false, error: "Furnace rusak!", msg: "Furnace rusak!" };
        }

        const cleanInput = String(inputItem || "iron_ore").toLowerCase().trim();
        const smeltRecipe = SMELT_RECIPES[cleanInput];
        if (!smeltRecipe) {
            return { success: false, ok: false, error: `Item ${cleanInput} tidak bisa di-smelt`, msg: `Item ${cleanInput} tidak bisa di-smelt` };
        }

        const inputBucket = cleanInput === "raw_meat" ? steveState.food : steveState.inventory;
        if ((inputBucket[cleanInput] || 0) <= 0) {
            return { success: false, ok: false, error: `Stok ${cleanInput} habis`, msg: `Stok ${cleanInput} habis` };
        }

        let usedFuel = null;
        if (smeltRecipe.requiresFuel) {
            usedFuel = resolveFuelItem(fuelItem);
            if (!usedFuel) {
                return { success: false, ok: false, error: "Butuh bahan bakar (coal/charcoal/wood)", msg: "Bahan bakar furnace habis" };
            }
            steveState.inventory[usedFuel] -= 1;
        } else {
            usedFuel = "self";
        }
        inputBucket[cleanInput] -= 1;

        const durationMs = typeof customDurationMs === "number" && customDurationMs > 0
            ? customDurationMs
            : smeltRecipe.durationMs;

        smeltingState.active = true;
        smeltingState.input = cleanInput;
        smeltingState.fuel = usedFuel === "self" ? "-" : usedFuel;
        smeltingState.output = smeltRecipe.output;
        smeltingState.progress = 0;
        smeltingState.durationMs = durationMs;
        smeltingState.pos = { x: furnace.x, y: furnace.y, z: furnace.z };
        updateSmeltingHud();
        playSmeltSound();
        pushStateToHost();

        const start = performance.now();
        let lastPush = 0;
        let lastSound = 0;

        try {
            while (true) {
                const elapsed = performance.now() - start;
                smeltingState.progress = Math.min(1, elapsed / durationMs);
                updateSmeltingHud();
                if (elapsed - lastSound >= 1400) {
                    playSmeltSound();
                    lastSound = elapsed;
                }
                if (elapsed - lastPush >= 200) {
                    pushStateToHost();
                    lastPush = elapsed;
                }
                if (elapsed >= durationMs) break;
                await sleepMs(80);
            }

            if (smeltRecipe.outputBucket === "food") {
                steveState.food[smeltRecipe.output] = (steveState.food[smeltRecipe.output] || 0) + 1;
            } else {
                steveState.inventory[smeltRecipe.output] = (steveState.inventory[smeltRecipe.output] || 0) + 1;
            }

            furnaceDurabilityMap[fKey] = Math.max(0, furnaceDurabilityMap[fKey] - 1);
            let brokenNote = "";
            if (furnaceDurabilityMap[fKey] === 0) {
                setWorldBlock(furnace.x, furnace.y, furnace.z, null);
                playBreakToolSound();
                brokenNote = " • Furnace rusak!";
            } else {
                playPickupSound();
            }

            smeltingState.active = false;
            smeltingState.progress = 1;
            updateSmeltingHud();
            const msg = `Smelt ${cleanInput} → +1 ${smeltRecipe.output} [dur ${furnaceDurabilityMap[fKey]}/${FURNACE_MAX_DURABILITY}]${brokenNote}`;
            lastActionSummary = msg;
            updateSurvivalHud();
            pushStateToHost();
            return {
                success: true,
                ok: true,
                input: cleanInput,
                output: smeltRecipe.output,
                fuel: smeltingState.fuel,
                furnaceDurability: furnaceDurabilityMap[fKey],
                msg: msg
            };
        } finally {
            if (smeltingState.active) {
                smeltingState.active = false;
                smeltingState.progress = 0;
                updateSmeltingHud();
                pushStateToHost();
            }
        }
    }

    function getNearestZombieObj() {
        let best = null;
        let bestDist = Infinity;
        for (const z of zombies) {
            if (z.health <= 0) continue;
            const d = Math.hypot(z.pos.x - steveState.pos.x, z.pos.y - steveState.pos.y, z.pos.z - steveState.pos.z);
            if (d < bestDist) {
                bestDist = d;
                best = { ref: z, dist: d };
            }
        }
        return best;
    }

    // =========================================================================
    // Endgame Mechanics: Armor, Enchantment, Villager Trading, Boss Fight
    // =========================================================================
    function gainXP(amount) {
        const gain = Math.max(0, Math.round(amount || 0));
        if (gain > 0) {
            steveState.xp = (steveState.xp || 0) + gain;
            updateSurvivalHud();
        }
        return steveState.xp;
    }

    function getXP() {
        return {
            success: true,
            xp: steveState.xp,
            level: Math.floor(steveState.xp / 5) + 1,
            msg: `XP Steve: ${steveState.xp} (Level ${Math.floor(steveState.xp / 5) + 1})`
        };
    }

    function craftArmor(typeOrName, materialArg) {
        let slot = String(typeOrName || "helmet").toLowerCase().trim();
        let mat = String(materialArg || "iron").toLowerCase().trim();
        if (slot.includes("_")) {
            const parts = slot.split("_");
            if (ARMOR_MATERIALS.includes(parts[0]) && ARMOR_SLOTS.includes(parts[1])) {
                mat = parts[0];
                slot = parts[1];
            }
        }
        if (!ARMOR_SLOTS.includes(slot) || !ARMOR_MATERIALS.includes(mat)) {
            return { success: false, ok: false, error: `Armor tidak dikenal: ${mat}_${slot}` };
        }
        const table = findNearestStation("crafting_table", 2.1);
        if (!table) {
            const msg = "Butuh crafting_table di dekat Steve (< 2 blok) untuk craft armor";
            lastActionSummary = msg;
            pushStateToHost();
            return { success: false, ok: false, error: msg, msg: msg };
        }
        const armorName = `${mat}_${slot}`;
        const matKey = mat === "iron" ? "iron_ingot" : mat;
        const cost = ARMOR_PIECE_COST[slot];
        if ((steveState.inventory[matKey] || 0) < cost) {
            const msg = `Bahan kurang untuk ${armorName} (butuh ${cost} ${matKey})`;
            return { success: false, ok: false, error: msg, msg: msg };
        }
        steveState.inventory[matKey] -= cost;
        steveState.inventory[armorName] = (steveState.inventory[armorName] || 0) + 1;
        equipArmor(slot, armorName);
        const msg = `Craft & pakai ${armorName} (DEF +${ARMOR_DEFENSE[mat][slot]})!`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, armor: armorName, slot: slot, defense: getTotalDefense(), msg: msg };
    }

    function equipArmor(slotArg, armorNameArg) {
        let slot = String(slotArg || "").toLowerCase().trim();
        let armorName = String(armorNameArg || "").toLowerCase().trim();
        if (!armorName && slot.includes("_")) {
            armorName = slot;
            slot = armorName.split("_")[1] || "helmet";
        }
        if (!ARMOR_SLOTS.includes(slot)) {
            return { success: false, ok: false, error: `Slot armor tidak valid: ${slot}` };
        }
        if (!armorName) {
            // Auto pick best armor in inventory for this slot
            const bestMat = ["diamond", "iron", "leather"].find(m => (steveState.inventory[`${m}_${slot}`] || 0) > 0);
            if (!bestMat) {
                return { success: false, ok: false, error: `Tidak punya armor untuk slot ${slot}` };
            }
            armorName = `${bestMat}_${slot}`;
        }
        if ((steveState.inventory[armorName] || 0) <= 0 && steveState.armor[slot] !== armorName) {
            return { success: false, ok: false, error: `${armorName} tidak ada di inventory` };
        }
        steveState.armor[slot] = armorName;
        steveState.armorDurability[slot] = ARMOR_MAX_DURABILITY;
        const msg = `Memakai ${armorName} di slot ${slot} (DEF total ${getTotalDefense()})`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, slot: slot, armor: armorName, defense: getTotalDefense(), msg: msg };
    }

    function enchantItem(itemArg, enchantArg, levelArg) {
        const table = findNearestStation("enchanting_table", 2.6);
        if (!table) {
            const msg = "Butuh enchanting_table di dekat Steve (< 2.5 blok)";
            lastActionSummary = msg;
            pushStateToHost();
            return { success: false, ok: false, error: msg, msg: msg };
        }
        const category = String(itemArg || "pickaxe").toLowerCase().trim();
        const enchantKey = Object.keys(ENCHANT_DEFS).find(k => k.toLowerCase() === String(enchantArg || "Efficiency").toLowerCase().trim()) || "Efficiency";
        const def = ENCHANT_DEFS[enchantKey];
        const level = Math.max(1, Math.min(def.maxLevel, Math.round(Number(levelArg) || 1)));
        const xpCost = level * 2;
        const lapisCost = level;

        if ((steveState.xp || 0) < xpCost) {
            const msg = `XP kurang untuk ${enchantKey} ${level} (butuh ${xpCost} XP, punya ${steveState.xp})`;
            return { success: false, ok: false, error: msg, msg: msg };
        }
        if ((steveState.inventory.lapis_lazuli || 0) < lapisCost) {
            const msg = `Lapis lazuli kurang (butuh ${lapisCost}, punya ${steveState.inventory.lapis_lazuli || 0})`;
            return { success: false, ok: false, error: msg, msg: msg };
        }

        steveState.xp -= xpCost;
        steveState.inventory.lapis_lazuli -= lapisCost;
        const targetBucket = (category === "sword" || category === "armor" || category === "pickaxe") ? category : def.target;
        const list = steveState.enchantments[targetBucket] || [];
        const existingIdx = list.findIndex(e => e.name === enchantKey);
        if (existingIdx >= 0) {
            list[existingIdx].level = Math.max(list[existingIdx].level, level);
        } else {
            list.push({ name: enchantKey, level: level });
        }
        steveState.enchantments[targetBucket] = list;
        playPickupSound();
        const msg = `Enchant ${targetBucket}: ${enchantKey} Lv.${level} berhasil! (sisa XP ${steveState.xp})`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, item: targetBucket, enchant: enchantKey, level: level, xpLeft: steveState.xp, msg: msg };
    }

    function tradeWithVillager(villagerArg, tradeIndexArg) {
        const nearV = villagerArg && villagerArg.pos ? { ref: villagerArg } : findNearestVillager(2.8);
        if (!nearV) {
            const msg = "Tidak ada villager di dekat Steve (< 2.5 blok)";
            lastActionSummary = msg;
            pushStateToHost();
            return { success: false, ok: false, error: msg, msg: msg };
        }
        const idx = Math.max(0, Math.min(DEFAULT_TRADES.length - 1, Math.round(Number(tradeIndexArg) || 0)));
        const trade = DEFAULT_TRADES[idx];
        const currentQty = steveState.inventory[trade.inputItem] || 0;
        if (currentQty < trade.inputQty) {
            const msg = `Item kurang untuk trade '${trade.label}' (punya ${currentQty} ${trade.inputItem})`;
            return { success: false, ok: false, error: msg, msg: msg };
        }
        steveState.inventory[trade.inputItem] -= trade.inputQty;
        if (trade.outputBucket === "food") {
            steveState.food[trade.outputItem] = (steveState.food[trade.outputItem] || 0) + trade.outputQty;
        } else {
            steveState.inventory[trade.outputItem] = (steveState.inventory[trade.outputItem] || 0) + trade.outputQty;
            equipCraftedTool(trade.outputItem);
        }
        gainXP(2);
        playPickupSound();
        const msg = `Trade dengan ${nearV.ref.name}: ${trade.label} (+2 XP)!`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, trade: trade.label, xp: steveState.xp, msg: msg };
    }

    function ensureBossMesh() {
        if (!useThree || !scene || typeof window.THREE === "undefined" || bossMesh) return;
        try {
            bossMesh = new THREE.Group();
            const bodyMat = new THREE.MeshStandardMaterial({ color: 0x161124, roughness: 0.4, metalness: 0.5 });
            const eyeMat = new THREE.MeshStandardMaterial({ color: 0xff2a6d, emissive: 0xff2a6d, emissiveIntensity: 1.4 });
            const wingMat = new THREE.MeshStandardMaterial({ color: 0x2a1c42, roughness: 0.6 });

            const body = new THREE.Mesh(new THREE.BoxGeometry(2.2, 1.3, 3.6), bodyMat);
            bossMesh.add(body);

            const head = new THREE.Mesh(new THREE.BoxGeometry(1.5, 1.2, 1.6), bodyMat);
            head.position.set(0, 0.35, 2.3);
            bossMesh.add(head);

            const eyeL = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.2, 0.12), eyeMat);
            eyeL.position.set(-0.38, 0.45, 3.12);
            const eyeR = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.2, 0.12), eyeMat);
            eyeR.position.set(0.38, 0.45, 3.12);
            bossMesh.add(eyeL, eyeR);

            bossLeftWing = new THREE.Group();
            const lw = new THREE.Mesh(new THREE.BoxGeometry(3.6, 0.16, 1.8), wingMat);
            lw.position.set(-1.8, 0, 0);
            bossLeftWing.position.set(-1.0, 0.4, 0.1);
            bossLeftWing.add(lw);
            bossMesh.add(bossLeftWing);

            bossRightWing = new THREE.Group();
            const rw = new THREE.Mesh(new THREE.BoxGeometry(3.6, 0.16, 1.8), wingMat);
            rw.position.set(1.8, 0, 0);
            bossRightWing.position.set(1.0, 0.4, 0.1);
            bossRightWing.add(rw);
            bossMesh.add(bossRightWing);

            bossMesh.visible = bossState.active;
            scene.add(bossMesh);
        } catch (_e) {}
    }

    function spawnBoss() {
        bossState.active = true;
        bossState.hp = 300;
        bossState.maxHp = 300;
        bossState.phase = 1;
        bossState.lastAttackMs = performance.now();
        bossState.fireballNote = "Ender Dragon muncul!";
        ensureBossMesh();
        if (bossMesh) bossMesh.visible = true;
        playBreakToolSound();
        const msg = "BOSS MUNCUL: Ender Dragon (300/300 HP — Fase 1)!";
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, boss: bossState.name, hp: bossState.hp, msg: msg };
    }

    function updateBoss(_deltaTimeMs) {
        if (!bossState.active) return;
        const now = performance.now();
        const atkInterval = bossState.phase === 2 ? 3200 : 4800;
        if (now - bossState.lastAttackMs >= atkInterval) {
            bossState.lastAttackMs = now;
            const isFireball = bossState.phase === 2 && Math.random() < 0.55;
            const rawDmg = isFireball ? 8 : (bossState.phase === 2 ? 7 : 5);
            bossState.fireballNote = isFireball ? "Fireball Dragon!" : "Serangan fisik Dragon!";
            takeDamage(rawDmg, isFireball ? "Fireball Ender Dragon" : "Serangan Ender Dragon");
        }
    }

    function attackBoss() {
        if (!bossState.active) {
            return { success: false, ok: false, error: "Boss tidak aktif. Spawn Ender Dragon dulu." };
        }
        if (steveState.hunger <= 0) {
            return { success: false, ok: false, error: "Terlalu lapar (0/20)! Makan dulu sebelum menyerang boss." };
        }
        lastCombatTimeMs = performance.now();
        swingTimer = 1.0;
        const sharp = getEnchantLevel("sword", "Sharpness");
        const strBonus = hasActivePotion("strength") ? 2 : 0;
        const baseDmg = 18 + (sharp * 4) + strBonus + (steveState.tools.pickaxe && steveState.tools.pickaxe.tier === "iron" ? 6 : 0);
        bossState.hp = Math.max(0, bossState.hp - baseDmg);
        bossState.phase = bossState.hp <= 150 ? 2 : 1;
        playMiningSound("iron_ore", true);

        if (bossState.hp === 0) {
            bossState.active = false;
            bossState.defeatedCount += 1;
            bossState.fireballNote = "Ender Dragon dikalahkan!";
            if (bossMesh) bossMesh.visible = false;
            steveState.inventory.diamond = (steveState.inventory.diamond || 0) + 5;
            steveState.inventory.emerald = (steveState.inventory.emerald || 0) + 6;
            steveState.inventory.ender_dragon_egg = (steveState.inventory.ender_dragon_egg || 0) + 1;
            gainXP(50);
            const winMsg = "VICTORY! Ender Dragon dikalahkan! (+5 diamond, +6 emerald, +1 ender_dragon_egg, +50 XP)";
            lastActionSummary = winMsg;
            updateSurvivalHud();
            pushStateToHost();
            return { success: true, ok: true, defeated: true, damage: baseDmg, msg: winMsg };
        }
        const msg = `Menyerang Ender Dragon (-${baseDmg} HP) → ${bossState.hp}/${bossState.maxHp} (Fase ${bossState.phase})`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, defeated: false, damage: baseDmg, hp: bossState.hp, phase: bossState.phase, msg: msg };
    }

    function dodgeBoss() {
        bossState.dodgeUntilMs = performance.now() + 2500;
        moveSteveTo(steveState.pos.x + (Math.random() < 0.5 ? -2 : 2), steveState.pos.y, steveState.pos.z);
        const msg = "Dodge! Menghindar dari serangan Ender Dragon (kebal 2.5s)";
        lastActionSummary = msg;
        pushStateToHost();
        return { success: true, ok: true, msg: msg };
    }

    function healInBoss() {
        if (totalFoodCount() > 0 && steveState.hunger < steveState.maxHunger) {
            eatFood("auto");
        }
        steveState.health = Math.min(steveState.maxHealth, steveState.health + 6);
        playPickupSound();
        const msg = `Heal! HP Steve pulih → ${steveState.health}/${steveState.maxHealth}`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, health: steveState.health, msg: msg };
    }

    async function fightBoss() {
        if (!bossState.active) {
            spawnBoss();
        }
        let rounds = 0;
        while (bossState.active && rounds < 20) {
            if (steveState.health < 8) {
                healInBoss();
            } else if (rounds % 3 === 1) {
                dodgeBoss();
            }
            const res = attackBoss();
            if (res.defeated) return res;
            rounds++;
            await sleepMs(260);
        }
        return {
            success: true,
            ok: true,
            hp: bossState.hp,
            phase: bossState.phase,
            msg: bossState.active
                ? `Pertarungan berlanjut — Ender Dragon HP ${bossState.hp}/${bossState.maxHp}`
                : "Ender Dragon dikalahkan!"
        };
    }

    function attackTarget(target) {
        if (steveState.hunger <= 0) {
            return { ok: false, msg: "Terlalu lapar (0/20)! Makan dulu sebelum bertarung." };
        }
        if (bossState.active && String(target || "").toLowerCase().includes("dragon")) {
            return attackBoss();
        }
        lastCombatTimeMs = performance.now();
        const found = getNearestZombieObj();
        if (!found) {
            return { ok: false, msg: "Tidak ada zombie aktif di dunia" };
        }
        const mob = found.ref;
        if (found.dist > 4.0) {
            moveSteveTo(mob.pos.x - 1, mob.pos.y, mob.pos.z);
        }
        swingTimer = 1.0;
        const strBonus = hasActivePotion("strength") ? 2 : 0;
        const dmg = 6 + getEnchantLevel("sword", "Sharpness") + strBonus;
        mob.health = Math.max(0, mob.health - dmg);
        if (mob.health === 0) {
            steveState.inventory.iron_ore = (steveState.inventory.iron_ore || 0) + 1;
            steveState.inventory.bone_meal = (steveState.inventory.bone_meal || 0) + 1;
            steveState.food.raw_meat = (steveState.food.raw_meat || 0) + 1;
            gainXP(5);
            return { ok: true, msg: `Menyerang ${target || mob.type} — zombie dikalahkan (+1 iron_ore, +1 raw_meat, +1 bone_meal, +5 XP)!` };
        }
        return { ok: true, msg: `Menyerang ${target || mob.type} (-${dmg}) HP sisa ${mob.health}` };
    }

    // =========================================================================
    // 4 Advanced Mechanics: Redstone, Potion, Fishing, Farming
    // =========================================================================
    let redstoneViewMode = false;
    const redstonePowerMap = {}; // "x,y,z" -> boolean
    const redstoneMetaMap = {};  // "x,y,z" -> { type, active, pulseUntilMs, pushed }
    const brewingState = { active: false, ingredient: "", output: "", progress: 0 };
    const fishingState = { active: false, progress: 0, lastCatch: "" };
    let potionTickAccumMs = 0;
    let redstoneTickAccumMs = 0;
    let cropTickAccumMs = 0;

    function posKey(x, y, z) {
        return `${Math.round(x)},${Math.round(y)},${Math.round(z)}`;
    }

    function registerRedstoneBlock(x, y, z, type, active) {
        const bx = Math.round(x);
        const by = Math.round(y);
        const bz = Math.round(z);
        const key = posKey(bx, by, bz);
        redstoneMetaMap[key] = { x: bx, y: by, z: bz, type: type, active: !!active, pulseUntilMs: 0, pushed: false };
        redstonePowerMap[key] = !!active;
        const entry = { pos: { x: bx, y: by, z: bz }, active: !!active };
        if (type === "redstone_wire" || type === "redstone_repeater") {
            if (!steveState.redstone.wires.some(w => posKey(w.pos.x, w.pos.y, w.pos.z) === key)) {
                steveState.redstone.wires.push(entry);
            }
        } else if (type === "piston") {
            if (!steveState.redstone.pistons.some(p => posKey(p.pos.x, p.pos.y, p.pos.z) === key)) {
                steveState.redstone.pistons.push(entry);
            }
        } else if (type === "lever" || type === "button" || type === "pressure_plate" || type === "redstone_torch") {
            if (!steveState.redstone.levers.some(l => posKey(l.pos.x, l.pos.y, l.pos.z) === key)) {
                steveState.redstone.levers.push(entry);
            }
        }
    }

    function isRedstonePoweredAt(x, y, z) {
        return !!redstonePowerMap[posKey(x, y, z)];
    }

    function countPoweredRedstone() {
        let count = 0;
        for (const k of Object.keys(redstonePowerMap)) {
            if (redstonePowerMap[k]) count++;
        }
        return count;
    }

    function markAllChunksDirtyForRedstone() {
        if (!useThree || typeof chunks === "undefined") return;
        for (let i = 0; i < chunks.length; i++) {
            chunks[i].dirty = true;
        }
    }

    function markBlockChunkDirty(wx, wy, wz) {
        if (!useThree || typeof chunks === "undefined") return;
        const ly = Math.round(wy) - BASE_Y_OFFSET;
        const cx = Math.floor(Math.round(wx) / CHUNK_SIZE);
        const cy = Math.floor(ly / CHUNK_SIZE);
        const cz = Math.floor(Math.round(wz) / CHUNK_SIZE);
        for (let i = 0; i < chunks.length; i++) {
            const c = chunks[i];
            if (Math.abs(c.cx - cx) <= 1 && Math.abs(c.cy - cy) <= 1 && Math.abs(c.cz - cz) <= 1) {
                c.dirty = true;
            }
        }
    }

    function updateRedstone(deltaTimeMs) {
        redstoneTickAccumMs += deltaTimeMs || 0;
        if (redstoneTickAccumMs < 250) return;
        redstoneTickAccumMs = 0;

        const now = performance.now();
        const prevSnapshot = Object.assign({}, redstonePowerMap);
        for (const key of Object.keys(redstoneMetaMap)) {
            redstonePowerMap[key] = false;
        }

        const queue = [];
        for (const key of Object.keys(redstoneMetaMap)) {
            const meta = redstoneMetaMap[key];
            if (meta.type === "redstone_torch") {
                redstonePowerMap[key] = true;
                queue.push(meta);
            } else if (meta.type === "lever" && meta.active) {
                redstonePowerMap[key] = true;
                queue.push(meta);
            } else if (meta.type === "button" && meta.pulseUntilMs > now) {
                redstonePowerMap[key] = true;
                queue.push(meta);
            } else if (meta.type === "pressure_plate") {
                const dist = Math.hypot(meta.x - steveState.pos.x, meta.z - steveState.pos.z);
                if (dist < 0.85 && Math.abs(meta.y - steveState.pos.y) <= 1) {
                    redstonePowerMap[key] = true;
                    queue.push(meta);
                }
            }
        }

        const dirs = [[1,0,0],[-1,0,0],[0,0,1],[0,0,-1],[0,1,0],[0,-1,0]];
        const visited = new Set();
        while (queue.length > 0) {
            const curr = queue.shift();
            const cKey = posKey(curr.x, curr.y, curr.z);
            if (visited.has(cKey)) continue;
            visited.add(cKey);
            for (const [dx, dy, dz] of dirs) {
                const nKey = posKey(curr.x + dx, curr.y + dy, curr.z + dz);
                const next = redstoneMetaMap[nKey];
                if (!next) continue;
                if (!redstonePowerMap[nKey]) {
                    redstonePowerMap[nKey] = true;
                    if (next.type === "redstone_wire" || next.type === "redstone_repeater") {
                        queue.push(next);
                    }
                }
            }
        }

        let changed = false;
        for (const key of Object.keys(redstoneMetaMap)) {
            const meta = redstoneMetaMap[key];
            const nowOn = !!redstonePowerMap[key];
            if (Boolean(prevSnapshot[key]) !== nowOn) {
                changed = true;
                markBlockChunkDirty(meta.x, meta.y, meta.z);
            }
            if (meta.type === "piston") {
                const frontZ = meta.z - 1;
                const targetZ = meta.z - 2;
                if (nowOn && !meta.pushed) {
                    const frontType = getBlockType(meta.x, meta.y, frontZ);
                    if (frontType && !getBlockType(meta.x, meta.y, targetZ)) {
                        setWorldBlock(meta.x, meta.y, frontZ, "air");
                        setWorldBlock(meta.x, meta.y, targetZ, frontType);
                        meta.pushed = true;
                        meta.pushedType = frontType;
                    }
                } else if (!nowOn && meta.pushed) {
                    const movedType = getBlockType(meta.x, meta.y, targetZ);
                    if (movedType && !getBlockType(meta.x, meta.y, frontZ)) {
                        setWorldBlock(meta.x, meta.y, targetZ, "air");
                        setWorldBlock(meta.x, meta.y, frontZ, movedType);
                    }
                    meta.pushed = false;
                }
            }
        }
        // Sync summary arrays active flags
        steveState.redstone.wires.forEach(w => { w.active = isRedstonePoweredAt(w.pos.x, w.pos.y, w.pos.z); });
        steveState.redstone.pistons.forEach(p => { p.active = isRedstonePoweredAt(p.pos.x, p.pos.y, p.pos.z); });
        steveState.redstone.levers.forEach(l => { l.active = isRedstonePoweredAt(l.pos.x, l.pos.y, l.pos.z); });
        if (changed) updateSurvivalHud();
    }

    function placeRedstone(typeArg, posArg) {
        const type = REDSTONE_BLOCKS.has(String(typeArg || "").toLowerCase().trim())
            ? String(typeArg).toLowerCase().trim()
            : "redstone_wire";
        const p = posArg ? normPos(posArg) : { x: steveState.pos.x + 1, y: steveState.pos.y, z: steveState.pos.z };
        const bx = Math.round(p.x);
        const by = Math.round(p.y);
        const bz = Math.round(p.z);
        if (type === "redstone_wire" && (steveState.inventory.redstone_wire || 0) <= 0 && (steveState.inventory.redstone_dust || 0) > 0) {
            steveState.inventory.redstone_dust -= 1;
        } else if ((steveState.inventory[type] || 0) > 0) {
            steveState.inventory[type] -= 1;
        } else {
            return { success: false, ok: false, error: `Stok ${type} habis` };
        }
        setWorldBlock(bx, by, bz, type);
        registerRedstoneBlock(bx, by, bz, type, type === "redstone_torch");
        updateRedstone(300);
        const msg = `Menaruh ${type} di (${bx},${by},${bz})`;
        lastActionSummary = msg;
        pushStateToHost();
        return { success: true, ok: true, type: type, pos: { x: bx, y: by, z: bz }, msg: msg };
    }

    function activateLever(posArg) {
        let targetMeta = null;
        if (posArg) {
            const np = normPos(posArg);
            targetMeta = redstoneMetaMap[posKey(np.x, np.y, np.z)];
        }
        if (!targetMeta) {
            let bestDist = Infinity;
            for (const key of Object.keys(redstoneMetaMap)) {
                const m = redstoneMetaMap[key];
                if (m.type === "lever" || m.type === "button") {
                    const d = Math.hypot(m.x - steveState.pos.x, m.y - steveState.pos.y, m.z - steveState.pos.z);
                    if (d < bestDist) { bestDist = d; targetMeta = m; }
                }
            }
        }
        if (!targetMeta) {
            return { success: false, ok: false, error: "Tidak ada lever/button di dunia" };
        }
        if (targetMeta.type === "button") {
            targetMeta.pulseUntilMs = performance.now() + 2000;
            updateRedstone(300);
            const msg = `Button ditekan di (${targetMeta.x},${targetMeta.y},${targetMeta.z}) — pulse 2 dtk!`;
            lastActionSummary = msg;
            pushStateToHost();
            return { success: true, ok: true, active: true, msg: msg };
        }
        targetMeta.active = !targetMeta.active;
        updateRedstone(300);
        const msg = `Lever di (${targetMeta.x},${targetMeta.y},${targetMeta.z}) → ${targetMeta.active ? "ON" : "OFF"}!`;
        lastActionSummary = msg;
        pushStateToHost();
        return { success: true, ok: true, active: targetMeta.active, msg: msg };
    }

    function buildPistonDoor() {
        const bx = Math.round(steveState.pos.x) - 2;
        const by = Math.round(steveState.pos.y);
        const bz = Math.round(steveState.pos.z);
        setWorldBlock(bx, by, bz, "lever");
        setWorldBlock(bx + 1, by, bz, "redstone_wire");
        setWorldBlock(bx + 1, by, bz - 1, "piston");
        setWorldBlock(bx + 1, by, bz - 2, "wood");
        registerRedstoneBlock(bx, by, bz, "lever", false);
        registerRedstoneBlock(bx + 1, by, bz, "redstone_wire", false);
        registerRedstoneBlock(bx + 1, by, bz - 1, "piston", false);
        updateRedstone(300);
        const msg = `Sirkuit Piston Door dibangun di (${bx},${by},${bz})! Toggle lever untuk membuka pintu.`;
        lastActionSummary = msg;
        pushStateToHost();
        return { success: true, ok: true, pos: { x: bx, y: by, z: bz }, msg: msg };
    }

    function toggleRedstoneView(forceValue) {
        redstoneViewMode = typeof forceValue === "boolean" ? forceValue : !redstoneViewMode;
        markAllChunksDirtyForRedstone();
        updateSurvivalHud();
        pushStateToHost();
        const msg = redstoneViewMode ? "Redstone View: AKTIF (Merah = ON, Abu = OFF)" : "Redstone View: NONAKTIF";
        lastActionSummary = msg;
        return { success: true, ok: true, redstoneView: redstoneViewMode, msg: msg };
    }

    function hasActivePotion(type) {
        return steveState.potions.some(p => p.type === type && p.duration > 0);
    }

    function updatePotions(deltaTimeMs) {
        if (!steveState.potions || steveState.potions.length === 0) return;
        const dtSec = (deltaTimeMs || 0) / 1000;
        let changed = false;
        potionTickAccumMs += deltaTimeMs || 0;
        const doTick = potionTickAccumMs >= 2000;
        if (doTick) potionTickAccumMs = 0;

        for (let i = steveState.potions.length - 1; i >= 0; i--) {
            const p = steveState.potions[i];
            p.duration -= dtSec;
            if (doTick) {
                if (p.type === "regeneration" && steveState.health < steveState.maxHealth) {
                    steveState.health = Math.min(steveState.maxHealth, steveState.health + 1);
                    changed = true;
                } else if (p.type === "poison") {
                    const mob = getNearestZombieObj();
                    if (mob && mob.dist <= 6) {
                        mob.ref.health = Math.max(0, mob.ref.health - 1);
                        changed = true;
                    }
                }
            }
            if (p.duration <= 0) {
                steveState.potions.splice(i, 1);
                changed = true;
            }
        }
        if (changed || doTick) updateSurvivalHud();
    }

    async function brewPotion(ingredientArg) {
        if (brewingState.active) {
            return { success: false, ok: false, error: "Brewing stand sedang bekerja..." };
        }
        const stand = findNearestStation("brewing_stand", 2.8);
        if (!stand) {
            return { success: false, ok: false, error: "Butuh brewing_stand di dekat Steve (< 2.8 blok)" };
        }
        const ing = String(ingredientArg || "sugar").toLowerCase().trim();
        const recipe = POTION_RECIPES[ing];
        if (!recipe) {
            return { success: false, ok: false, error: `Bahan potion tidak dikenal: ${ing}` };
        }
        if ((steveState.inventory.water_bottle || 0) <= 0) {
            return { success: false, ok: false, error: "Butuh water_bottle di inventory" };
        }
        if ((steveState.inventory[ing] || 0) <= 0) {
            return { success: false, ok: false, error: `Bahan ${ing} habis di inventory` };
        }
        steveState.inventory.water_bottle -= 1;
        steveState.inventory[ing] -= 1;

        brewingState.active = true;
        brewingState.ingredient = ing;
        brewingState.output = `${recipe.type}_potion`;
        brewingState.progress = 0;
        const durationMs = 10000;
        const startMs = performance.now();
        while (performance.now() - startMs < durationMs) {
            brewingState.progress = Math.min(1, (performance.now() - startMs) / durationMs);
            updateSurvivalHud();
            pushStateToHost();
            await sleepMs(160);
        }
        brewingState.active = false;
        brewingState.progress = 0;
        steveState.potionStock[recipe.type] = (steveState.potionStock[recipe.type] || 0) + 1;
        playPickupSound();
        gainXP(2);
        const msg = `Potion ${recipe.type} selesai diracik (+2 XP)!`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, potion: recipe.type, effect: recipe.effect, msg: msg };
    }

    function drinkPotion(typeArg) {
        const type = String(typeArg || "healing").toLowerCase().trim();
        if ((steveState.potionStock[type] || 0) <= 0) {
            return { success: false, ok: false, error: `Stok potion ${type} habis` };
        }
        steveState.potionStock[type] -= 1;
        if (type === "healing") {
            steveState.health = Math.min(steveState.maxHealth, steveState.health + 4);
            playPickupSound();
            const msg = `Minum Healing Potion (+4 HP) → ${steveState.health}/${steveState.maxHealth}`;
            lastActionSummary = msg;
            updateSurvivalHud();
            pushStateToHost();
            return { success: true, ok: true, type: type, health: steveState.health, msg: msg };
        }
        const meta = {
            speed: { duration: 60, effect: "Kecepatan +20%" },
            strength: { duration: 60, effect: "Damage +2" },
            regeneration: { duration: 10, effect: "+1 HP / 2 dtk" },
            poison: { duration: 10, effect: "Musuh -1 HP / 2 dtk" }
        }[type] || { duration: 30, effect: "Efek aktif" };

        const existing = steveState.potions.find(p => p.type === type);
        if (existing) {
            existing.duration = meta.duration;
        } else {
            steveState.potions.push({ type: type, duration: meta.duration, effect: meta.effect });
        }
        playPickupSound();
        const msg = `Minum ${type} Potion (${meta.effect}, ${meta.duration} dtk)!`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, type: type, duration: meta.duration, msg: msg };
    }

    function makeBrewingStand() {
        const c = craftItem("brewing_stand", false);
        if (!c.ok) return { success: false, ok: false, error: c.msg };
        const placePos = { x: steveState.pos.x + 1, y: steveState.pos.y, z: steveState.pos.z };
        placeAt("brewing_stand", placePos.x, placePos.y, placePos.z);
        return { success: true, ok: true, pos: placePos, msg: "Brewing Stand dibuat & ditaruh di dekat Steve!" };
    }

    function craftFishingRod() {
        const c = craftItem("fishing_rod", false);
        return { success: c.ok, ok: c.ok, msg: c.msg, error: c.ok ? undefined : c.msg };
    }

    async function fishInWater() {
        if (fishingState.active) {
            return { success: false, ok: false, error: "Sedang memancing..." };
        }
        if (!steveState.fishingRod && (steveState.inventory.fishing_rod || 0) <= 0) {
            return { success: false, ok: false, error: "Craft fishing_rod dulu (3 stick + 2 string)" };
        }
        const water = findNearestBlock("water", steveState.pos, 4.5);
        if (!water) {
            return { success: false, ok: false, error: "Dekati air (< 4 blok) untuk memancing" };
        }
        fishingState.active = true;
        fishingState.progress = 0;
        const waitMs = 5000 + Math.floor(Math.random() * 10000); // 5-15 detik
        const startMs = performance.now();
        while (performance.now() - startMs < waitMs) {
            fishingState.progress = Math.min(1, (performance.now() - startMs) / waitMs);
            updateSurvivalHud();
            pushStateToHost();
            await sleepMs(160);
        }
        fishingState.active = false;
        fishingState.progress = 0;
        const roll = Math.random();
        let caught = "raw_fish";
        if (roll > 0.94) caught = "treasure_map";
        else if (roll > 0.85) caught = "leather_boots";
        else if (roll > 0.74) caught = "fishing_rod";
        else if (roll > 0.60) caught = "string";
        else caught = "raw_fish";

        if (caught === "raw_fish") {
            steveState.food.raw_fish = (steveState.food.raw_fish || 0) + 1;
        }
        steveState.inventory[caught] = (steveState.inventory[caught] || 0) + 1;
        fishingState.lastCatch = caught;
        gainXP(2);
        playPickupSound();
        const msg = `Dapat ${caught} dari memancing (+2 XP)!`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, item: caught, msg: msg };
    }

    function cookFish() {
        return smeltInFurnace("raw_fish", "coal_ore");
    }

    function findCropAt(x, y, z) {
        const key = posKey(x, y, z);
        return steveState.crops.find(c => posKey(c.pos.x, c.pos.y, c.pos.z) === key) || null;
    }

    function craftHoe(tierArg) {
        const t = String(tierArg || "wooden").toLowerCase().trim();
        const item = t === "stone" ? "stone_hoe" : (t === "iron" ? "iron_hoe" : "wooden_hoe");
        const c = craftItem(item, false);
        return { success: c.ok, ok: c.ok, msg: c.msg, error: c.ok ? undefined : c.msg };
    }

    function tillSoil(posArg) {
        if (!steveState.tools.hoe && (steveState.inventory.hoe || 0) <= 0) {
            return { success: false, ok: false, error: "Butuh hoe untuk mengolah tanah" };
        }
        const target = posArg ? normPos(posArg) : (() => {
            const d = findNearestBlock("dirt", steveState.pos, 4) || findNearestBlock("grass", steveState.pos, 4);
            return d ? d.pos : { x: steveState.pos.x - 1, y: steveState.pos.y - 1, z: steveState.pos.z };
        })();
        const bx = Math.round(target.x);
        const by = Math.round(target.y);
        const bz = Math.round(target.z);
        const bType = getBlockType(bx, by, bz);
        if (bType !== "dirt" && bType !== "grass" && bType !== "farmland") {
            return { success: false, ok: false, error: `Blok di (${bx},${by},${bz}) bukan dirt/grass (${bType || "air"})` };
        }
        setWorldBlock(bx, by, bz, "farmland");
        if (steveState.tools.hoe) {
            steveState.tools.hoe.durability = Math.max(0, steveState.tools.hoe.durability - 1);
        }
        playMiningSound("dirt", true);
        const msg = `Mengubah ${bType} → farmland di (${bx},${by},${bz})`;
        lastActionSummary = msg;
        pushStateToHost();
        return { success: true, ok: true, pos: { x: bx, y: by, z: bz }, msg: msg };
    }

    function plantSeeds(posArg, typeArg) {
        const type = ["wheat", "carrot", "potato"].includes(String(typeArg || "wheat").toLowerCase().trim())
            ? String(typeArg).toLowerCase().trim()
            : "wheat";
        if ((steveState.seeds[type] || 0) <= 0) {
            return { success: false, ok: false, error: `Bibit ${type}_seeds habis` };
        }
        let farmlandPos = posArg ? normPos(posArg) : null;
        if (!farmlandPos) {
            const fl = findNearestBlock("farmland", steveState.pos, 6);
            if (!fl) {
                return { success: false, ok: false, error: "Tidak ada farmland di dekat Steve" };
            }
            farmlandPos = fl.pos;
        }
        const bx = Math.round(farmlandPos.x);
        const by = Math.round(farmlandPos.y) + 1;
        const bz = Math.round(farmlandPos.z);
        steveState.seeds[type] -= 1;
        const seedInvKey = `${type}_seeds`;
        if ((steveState.inventory[seedInvKey] || 0) > 0) steveState.inventory[seedInvKey] -= 1;
        setWorldBlock(bx, by, bz, type);
        const existing = findCropAt(bx, by, bz);
        if (existing) {
            existing.type = type;
            existing.stage = 0;
            existing.plantedAt = Date.now();
        } else {
            steveState.crops.push({ pos: { x: bx, y: by, z: bz }, type: type, stage: 0, plantedAt: Date.now() });
        }
        playPickupSound();
        const msg = `Menanam ${type}_seeds di (${bx},${by},${bz}) (tahap 0/${CROP_MAX_STAGE})`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, type: type, pos: { x: bx, y: by, z: bz }, msg: msg };
    }

    function updateCrops(deltaTimeMs) {
        if (!steveState.crops || steveState.crops.length === 0) return;
        cropTickAccumMs += deltaTimeMs || 0;
        if (cropTickAccumMs < CROP_STAGE_MS) return;
        cropTickAccumMs = 0;
        let grew = false;
        for (const c of steveState.crops) {
            if (c.stage < CROP_MAX_STAGE) {
                c.stage += 1;
                markBlockChunkDirty(c.pos.x, c.pos.y, c.pos.z);
                grew = true;
            }
        }
        if (grew) updateSurvivalHud();
    }

    function harvestCrops(posArg) {
        let idx = -1;
        if (posArg) {
            const np = normPos(posArg);
            const k = posKey(np.x, np.y, np.z);
            idx = steveState.crops.findIndex(c => posKey(c.pos.x, c.pos.y, c.pos.z) === k);
        }
        if (idx < 0) {
            idx = steveState.crops.findIndex(c => c.stage >= CROP_MAX_STAGE);
        }
        if (idx < 0) {
            return { success: false, ok: false, error: "Belum ada tanaman matang (tahap 4/4)" };
        }
        const crop = steveState.crops[idx];
        steveState.crops.splice(idx, 1);
        setWorldBlock(crop.pos.x, crop.pos.y, crop.pos.z, "air");
        steveState.inventory[crop.type] = (steveState.inventory[crop.type] || 0) + 2;
        if (crop.type === "carrot" || crop.type === "potato") {
            steveState.food[crop.type] = (steveState.food[crop.type] || 0) + 2;
        }
        steveState.seeds[crop.type] = (steveState.seeds[crop.type] || 0) + 2;
        const seedInvKey = `${crop.type}_seeds`;
        steveState.inventory[seedInvKey] = (steveState.inventory[seedInvKey] || 0) + 2;
        gainXP(1);
        playPickupSound();
        const msg = `Panen ${crop.type} (+2 hasil, +2 ${seedInvKey}, +1 XP)!`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, crop: crop.type, msg: msg };
    }

    function useBoneMeal(posArg) {
        if ((steveState.inventory.bone_meal || 0) <= 0) {
            return { success: false, ok: false, error: "bone_meal habis (kalahkan zombie untuk dapat)" };
        }
        let crop = null;
        if (posArg) {
            const np = normPos(posArg);
            crop = findCropAt(np.x, np.y, np.z);
        }
        if (!crop) {
            crop = steveState.crops.find(c => c.stage < CROP_MAX_STAGE) || null;
        }
        if (!crop) {
            return { success: false, ok: false, error: "Tidak ada tanaman yang butuh bone_meal" };
        }
        steveState.inventory.bone_meal -= 1;
        crop.stage = Math.min(CROP_MAX_STAGE, crop.stage + 1);
        markBlockChunkDirty(crop.pos.x, crop.pos.y, crop.pos.z);
        playPickupSound();
        const msg = `Bone meal dipakai pada ${crop.type} → tahap ${crop.stage}/${CROP_MAX_STAGE}`;
        lastActionSummary = msg;
        updateSurvivalHud();
        pushStateToHost();
        return { success: true, ok: true, crop: crop.type, stage: crop.stage, msg: msg };
    }

    window.applyDecision = function (rawDecision) {
        try {
            const decision = typeof rawDecision === "string" ? JSON.parse(rawDecision) : rawDecision;
            if (!decision || typeof decision !== "object") return false;

            const action = String(decision.action || "wait").toLowerCase().trim();
            const reason = decision.reason ? String(decision.reason) : "";
            let resultMsg = reason || action;

            if (action === "move_to") {
                const pos = decision.pos || {};
                const tx = typeof pos.x === "number" ? pos.x : steveState.pos.x;
                const tz = typeof pos.z === "number" ? pos.z : steveState.pos.z;
                const ty = typeof pos.y === "number" ? pos.y : getSurfaceY(tx, tz);
                moveSteveTo(tx, ty, tz);
                resultMsg = `Bergerak ke (${steveState.pos.x},${steveState.pos.y},${steveState.pos.z})`;
            } else if (action === "mine_block") {
                const pos = decision.pos || { x: steveState.pos.x + 1, y: steveState.pos.y, z: steveState.pos.z };
                resultMsg = `Mulai menambang di (${Math.round(pos.x)},${Math.round(pos.y)},${Math.round(pos.z)})...`;
                mineBlockWithTime(pos).catch(function () {});
            } else if (action === "place_block") {
                const pos = decision.pos || { x: steveState.pos.x + 1, y: steveState.pos.y, z: steveState.pos.z };
                resultMsg = placeAt(decision.block || "wood", pos.x, pos.y, pos.z).msg;
            } else if (action === "craft") {
                resultMsg = craftItem(decision.item || "wooden_pickaxe", false).msg;
            } else if (action === "craft_at_table") {
                resultMsg = craftAtTable(decision.item || "stone_pickaxe").msg;
            } else if (action === "craft_armor") {
                resultMsg = craftArmor(decision.slot || "helmet", decision.material || "iron").msg;
            } else if (action === "equip_armor") {
                resultMsg = equipArmor(decision.slot || "helmet", decision.armor || "").msg;
            } else if (action === "enchant") {
                resultMsg = enchantItem(decision.item || "pickaxe", decision.enchant || "Efficiency", decision.level || 1).msg;
            } else if (action === "trade") {
                resultMsg = tradeWithVillager(null, decision.trade_index || 0).msg;
            } else if (action === "spawn_boss") {
                resultMsg = spawnBoss().msg;
            } else if (action === "fight_boss") {
                resultMsg = "Menghadapi Ender Dragon...";
                fightBoss().catch(function () {});
            } else if (action === "place_redstone") {
                resultMsg = placeRedstone(decision.block || decision.type || "redstone_wire", decision.pos).msg;
            } else if (action === "activate_lever") {
                resultMsg = activateLever(decision.pos).msg;
            } else if (action === "build_piston_door") {
                resultMsg = buildPistonDoor().msg;
            } else if (action === "toggle_redstone_view") {
                resultMsg = toggleRedstoneView(decision.enabled).msg;
            } else if (action === "brew_potion") {
                resultMsg = `Mulai meracik potion (${decision.ingredient || "sugar"})...`;
                brewPotion(decision.ingredient || "sugar").catch(function () {});
            } else if (action === "drink_potion") {
                resultMsg = drinkPotion(decision.type || "healing").msg;
            } else if (action === "fish") {
                resultMsg = "Mulai memancing...";
                fishInWater().catch(function () {});
            } else if (action === "till_soil") {
                resultMsg = tillSoil(decision.pos).msg;
            } else if (action === "plant_seeds") {
                resultMsg = plantSeeds(decision.pos, decision.crop || decision.type || "wheat").msg;
            } else if (action === "harvest_crops") {
                resultMsg = harvestCrops(decision.pos).msg;
            } else if (action === "use_bone_meal") {
                resultMsg = useBoneMeal(decision.pos).msg;
            } else if (action === "smelt") {
                const inp = decision.input || "iron_ore";
                const fuel = decision.fuel || "coal_ore";
                resultMsg = `Mulai memasak ${inp} di furnace...`;
                smeltInFurnace(inp, fuel).catch(function () {});
            } else if (action === "eat") {
                resultMsg = eatFood(decision.food || "auto").msg;
            } else if (action === "attack") {
                resultMsg = attackTarget(decision.target || "zombie").msg;
            } else if (action === "use_skill") {
                resultMsg = reason || `Menjalankan skill ${decision.skill_id || ""}`.trim();
            } else if (action === "wait" || action === "done") {
                resultMsg = reason || (action === "done" ? "Tugas selesai" : "Menunggu");
            }

            lastActionSummary = reason ? `${resultMsg} (${reason})` : resultMsg;
            pushStateToHost();
            updateHudBadge();
            return true;
        } catch (err) {
            console.error("applyDecision error:", err);
            return false;
        }
    };

    // --- Skill Library Helper Functions (Voyager-style) ---
    function normPos(p) {
        if (Array.isArray(p)) {
            return {
                x: Number(p[0] ?? steveState.pos.x),
                y: Number(p[1] ?? steveState.pos.y),
                z: Number(p[2] ?? steveState.pos.z)
            };
        }
        if (p && typeof p === "object") {
            return {
                x: typeof p.x === "number" ? p.x : steveState.pos.x,
                y: typeof p.y === "number" ? p.y : steveState.pos.y,
                z: typeof p.z === "number" ? p.z : steveState.pos.z
            };
        }
        return { x: steveState.pos.x, y: steveState.pos.y, z: steveState.pos.z };
    }

    function distance(a, b) {
        const pa = normPos(a);
        const pb = normPos(b);
        return Math.sqrt(
            Math.pow(pa.x - pb.x, 2) +
            Math.pow(pa.y - pb.y, 2) +
            Math.pow(pa.z - pb.z, 2)
        );
    }

    function moveTo(pos) {
        if (!pos) {
            return { success: false, error: "Invalid pos for moveTo" };
        }
        const np = normPos(pos);
        const ty = (Array.isArray(pos) ? typeof pos[1] === "number" : typeof pos.y === "number")
            ? np.y
            : getSurfaceY(np.x, np.z);
        moveSteveTo(np.x, ty, np.z);
        return { success: true, pos: getStevePos() };
    }

    function mineBlock(pos) {
        return mineBlockWithTime(pos);
    }

    function placeBlock(pos, block) {
        const target = pos ? normPos(pos) : { x: steveState.pos.x + 1, y: steveState.pos.y, z: steveState.pos.z };
        const res = placeAt(block || "wood", target.x, target.y, target.z);
        lastActionSummary = res.msg;
        return { success: res.ok, msg: res.msg };
    }

    function craft(item) {
        const res = craftItem(item || "wooden_pickaxe");
        lastActionSummary = res.msg;
        return { success: res.ok, msg: res.msg };
    }

    function attack(target) {
        const res = attackTarget(target || "zombie");
        lastActionSummary = res.msg;
        return { success: res.ok, msg: res.msg };
    }

    function findNearestBlock(type, aroundPos, radius) {
        const wantedName = String(type || "wood").toLowerCase().trim();
        const wantedBid = BID[wantedName];
        if (!wantedBid) return null;

        const center = normPos(aroundPos || steveState.pos);
        const sx = Math.round(center.x);
        const sy = Math.round(center.y) - BASE_Y_OFFSET;
        const sz = Math.round(center.z);
        const maxR = typeof radius === "number" ? Math.max(1, Math.round(radius)) : 48;

        let best = null;
        let bestDistSq = Infinity;

        // Expanding ring scan centered on aroundPos (fast even on 64x32x64)
        for (let r = 0; r <= maxR; r += 1) {
            if (best && r * r > bestDistSq) break;
            const xMin = Math.max(0, sx - r);
            const xMax = Math.min(WORLD_X - 1, sx + r);
            const zMin = Math.max(0, sz - r);
            const zMax = Math.min(WORLD_Z - 1, sz + r);
            for (let x = xMin; x <= xMax; x++) {
                for (let z = zMin; z <= zMax; z++) {
                    if (r > 0 && x > xMin && x < xMax && z > zMin && z < zMax) continue;
                    for (let ly = 0; ly < WORLD_Y; ly++) {
                        if (blocks[idxOf(x, ly, z)] === wantedBid) {
                            const dx = x - sx;
                            const dy = ly - sy;
                            const dz = z - sz;
                            const dSq = dx * dx + dy * dy + dz * dz;
                            if (dSq < bestDistSq) {
                                bestDistSq = dSq;
                                best = {
                                    type: wantedName,
                                    pos: { x, y: ly + BASE_Y_OFFSET, z },
                                    dist: Math.sqrt(dSq)
                                };
                            }
                        }
                    }
                }
            }
        }
        return best;
    }

    function findBiome(biomeType, aroundPos) {
        const wanted = String(biomeType || "plains").toLowerCase().trim();
        const center = normPos(aroundPos || steveState.pos);
        let best = null;
        let bestDist = Infinity;

        for (let x = 6; x < WORLD_X - 6; x += 2) {
            for (let z = 6; z < WORLD_Z - 6; z += 2) {
                if (getBiomeAt(x, z) !== wanted) continue;
                // Keep new houses slightly away from the village crossroad center
                if (wanted === "plains" &&
                    Math.abs(x - villageInfo.pos.x) < 12 &&
                    Math.abs(z - villageInfo.pos.z) < 12) {
                    continue;
                }
                const wy = getSurfaceY(x, z);
                const d = distance([x, wy, z], center);
                if (d < bestDist) {
                    bestDist = d;
                    best = [x, wy, z];
                }
            }
        }
        return best;
    }

    function findNearestZombie() {
        const found = getNearestZombieObj();
        if (!found) return null;
        const z = found.ref;
        return {
            id: z.id,
            type: z.type,
            pos: { x: Math.round(z.pos.x), y: Math.round(z.pos.y), z: Math.round(z.pos.z) },
            health: z.health,
            dist: found.dist
        };
    }

    function getInventory() {
        return Object.assign({}, steveState.inventory);
    }

    function getStevePos() {
        return { x: Math.round(steveState.pos.x), y: Math.round(steveState.pos.y), z: Math.round(steveState.pos.z) };
    }

    // Alias `steve` for skills that access steve.pos / steve.inventory directly
    const steve = steveState;
    window.steve = steveState;
    window.distance = distance;
    window.findBiome = findBiome;
    window.moveTo = moveTo;
    window.mineBlock = mineBlock;
    window.placeBlock = placeBlock;
    window.craft = craft;
    window.attack = attack;
    window.findNearestBlock = findNearestBlock;
    window.findNearestZombie = findNearestZombie;
    window.getInventory = getInventory;
    window.getStevePos = getStevePos;
    window.craftAtTable = craftAtTable;
    window.craftFromGrid = craftFromGrid;
    window.smeltInFurnace = smeltInFurnace;
    window.eatFood = eatFood;
    window.takeDamage = takeDamage;
    window.respawn = respawn;
    window.updateHunger = updateHunger;
    window.updateHealthRegen = updateHealthRegen;
    window.findNearestStation = findNearestStation;
    window.findNearestVillager = findNearestVillager;
    window.craftArmor = craftArmor;
    window.equipArmor = equipArmor;
    window.enchantItem = enchantItem;
    window.getXP = getXP;
    window.tradeWithVillager = tradeWithVillager;
    window.spawnBoss = spawnBoss;
    window.attackBoss = attackBoss;
    window.dodgeBoss = dodgeBoss;
    window.healInBoss = healInBoss;
    window.fightBoss = fightBoss;
    window.updateBoss = updateBoss;
    window.updateRedstone = updateRedstone;
    window.placeRedstone = placeRedstone;
    window.activateLever = activateLever;
    window.buildPistonDoor = buildPistonDoor;
    window.toggleRedstoneView = toggleRedstoneView;
    window.brewPotion = brewPotion;
    window.drinkPotion = drinkPotion;
    window.makeBrewingStand = makeBrewingStand;
    window.craftFishingRod = craftFishingRod;
    window.fishInWater = fishInWater;
    window.cookFish = cookFish;
    window.craftHoe = craftHoe;
    window.tillSoil = tillSoil;
    window.plantSeeds = plantSeeds;
    window.updateCrops = updateCrops;
    window.harvestCrops = harvestCrops;
    window.useBoneMeal = useBoneMeal;
    window.setWorldBlock = setWorldBlock;
    window.getSurfaceY = getSurfaceY;
    window.rebuildDirtyChunksNow = rebuildDirtyChunksNow;
    window.getBlueprintScene = function () { return scene || null; };
    window.getWorldBounds = function () {
        return { worldX: WORLD_X, worldY: WORLD_Y, worldZ: WORLD_Z, baseY: BASE_Y_OFFSET };
    };
    window.focusCameraOnTarget = function (localX, localY, localZ) {
        if (!useThree || !camera) return;
        const dx = localX - steveState.pos.x;
        const dz = localZ - steveState.pos.z;
        if (Math.hypot(dx, dz) > 0.5) {
            camYaw = Math.atan2(-dx, -dz);
            camPitch = Math.max(0.45, Math.min(1.05, camPitch));
        }
    };
    window.setLastAction = function (msg) {
        lastActionSummary = String(msg || "");
        updateHudBadge();
    };
    window.pushGameState = pushStateToHost;

    window.teleportTo = function (x, y, z) {
        moveSteveTo(x, y, z);
        lastActionSummary = `Teleport ke (${steveState.pos.x},${steveState.pos.y},${steveState.pos.z})`;
        pushStateToHost();
        updateHudBadge();
        return getStevePos();
    };

    window.teleportToVillage = function () {
        return window.teleportTo(villageInfo.pos.x + 2, villageInfo.pos.y, villageInfo.pos.z + 3);
    };

    window.teleportToCave = function (idx) {
        const cave = cavesInfo[idx || 0] || cavesInfo[0];
        return window.teleportTo(cave.pos.x, cave.pos.y, cave.pos.z);
    };

    window.mineBlockWithTime = mineBlockWithTime;
    window.pickupNearbyDrops = pickupNearbyDrops;

    function normalizeSkillResult(evalResult) {
        if (evalResult && typeof evalResult === "object" && evalResult.success === false) {
            const errMsg = evalResult.error || evalResult.msg || "Skill gagal dijalankan";
            lastActionSummary = `Skill gagal: ${errMsg}`;
            pushStateToHost();
            updateHudBadge();
            return { success: false, error: errMsg, result: evalResult };
        }
        const msg = (evalResult && typeof evalResult === "object" && (evalResult.message || evalResult.msg))
            ? (evalResult.message || evalResult.msg)
            : "Skill executed";
        lastActionSummary = msg;
        pushStateToHost();
        updateHudBadge();
        return { success: true, message: msg, result: evalResult || null };
    }

    function wrapSkillCode(code) {
        const trimmed = String(code || "").trim();
        const isAsync = /\basync\s+function\b/.test(trimmed) || /\bawait\b/.test(trimmed);
        if (!isAsync) {
            return { isAsync: false, source: trimmed };
        }
        // Auto-return & await trailing bare skill invocation like `mineWood();`
        const replaced = trimmed.replace(
            /(?:^|\n)([a-zA-Z_$][a-zA-Z0-9_$]*\s*\([^;\n]*\))\s*;?\s*$/,
            function (_m, call) {
                return `\nreturn await ${call};`;
            }
        );
        return { isAsync: true, source: `(async () => {\n${replaced}\n})()` };
    }

    window.applySkill = function (code) {
        try {
            const wrapped = wrapSkillCode(code);
            const evalResult = eval(wrapped.source);
            if (evalResult && typeof evalResult.then === "function") {
                return evalResult.then(
                    (resolved) => normalizeSkillResult(resolved),
                    (err) => {
                        const errMsg = err && err.message ? err.message : String(err);
                        lastActionSummary = `Skill error: ${errMsg}`;
                        pushStateToHost();
                        return { success: false, error: errMsg };
                    }
                );
            }
            return normalizeSkillResult(evalResult);
        } catch (e) {
            const errMsg = e && e.message ? e.message : String(e);
            lastActionSummary = `Skill error: ${errMsg}`;
            pushStateToHost();
            return { success: false, error: errMsg };
        }
    };

    window.applySkillWithCallback = function (reqId, code) {
        const finish = (payload) => {
            try {
                if (window.Android && typeof window.Android.onSkillResult === "function") {
                    window.Android.onSkillResult(String(reqId), JSON.stringify(payload));
                }
            } catch (_e) {}
        };
        try {
            Promise.resolve(window.applySkill(code)).then(
                (res) => finish(res),
                (err) => finish({ success: false, error: err && err.message ? err.message : String(err) })
            );
        } catch (e) {
            finish({ success: false, error: e && e.message ? e.message : String(e) });
        }
    };

    function pushStateToHost() {
        const snapshot = syncGlobalState();
        const json = JSON.stringify(snapshot);
        if (window.Android && typeof window.Android.onGameState === "function") {
            try {
                window.Android.onGameState(json);
            } catch (e) {}
        }
        try {
            fetch("http://127.0.0.1:8080/game_state", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: json
            }).catch(function () {});
        } catch (e) {}
    }

    function pollServerDecision() {
        try {
            fetch("http://127.0.0.1:8080/game_decision")
                .then((resp) => (resp.ok ? resp.json() : null))
                .then((payload) => {
                    if (payload && payload.seq && payload.seq !== window.__lastServerSeq && payload.decision) {
                        window.__lastServerSeq = payload.seq;
                        window.applyDecision(payload.decision);
                    }
                })
                .catch(function () {});
        } catch (e) {}
    }

    function bindTouchControls() {
        function moveDelta(dx, dz) {
            const now = performance.now();
            const moveCd = steveState.hunger < 6 ? 320 : 120;
            if (now - lastMoveCooldownMs < moveCd) return;
            lastMoveCooldownMs = now;
            const nx = steveState.pos.x + dx;
            const nz = steveState.pos.z + dz;
            const nextY = (steveState.pos.y < SEA_LEVEL_LOCAL + BASE_Y_OFFSET - 1)
                ? steveState.pos.y
                : getSurfaceY(nx, nz);
            moveSteveTo(nx, nextY, nz);
            lastActionSummary = `Manual gerak ke (${steveState.pos.x},${steveState.pos.y},${steveState.pos.z})`;
            pushStateToHost();
            updateHudBadge();
        }

        const btnFwd = document.getElementById("btn-fwd");
        const btnBack = document.getElementById("btn-back");
        const btnLeft = document.getElementById("btn-left");
        const btnRight = document.getElementById("btn-right");
        const btnMine = document.getElementById("btn-mine");
        const btnPlace = document.getElementById("btn-place");

        if (btnFwd) btnFwd.addEventListener("click", () => moveDelta(0, -1));
        if (btnBack) btnBack.addEventListener("click", () => moveDelta(0, 1));
        if (btnLeft) btnLeft.addEventListener("click", () => moveDelta(-1, 0));
        if (btnRight) btnRight.addEventListener("click", () => moveDelta(1, 0));
        if (btnMine) btnMine.addEventListener("click", () => {
            mineBlockWithTime({ x: steveState.pos.x + 1, y: steveState.pos.y, z: steveState.pos.z });
        });
        if (btnPlace) btnPlace.addEventListener("click", () => {
            lastActionSummary = placeAt("wood", steveState.pos.x + 1, steveState.pos.y, steveState.pos.z).msg;
            pushStateToHost();
        });
    }

    // Boot
    let booted = false;
    function bootBlockWorld() {
        if (booted) return;
        booted = true;

        buildInitialWorld();
        if (typeof window.THREE !== "undefined") {
            try {
                useThree = true;
                initThreeJsRenderer();
            } catch (e) {
                console.warn("Three.js init failed, using 2.5D fallback:", e);
                useThree = false;
                initFallbackCanvasRenderer();
            }
        } else {
            useThree = false;
            initFallbackCanvasRenderer();
        }

        bindTouchControls();
        pushStateToHost();
        updateHudBadge();
        animate();

        setInterval(function () {
            pushStateToHost();
            pollServerDecision();
        }, 1000);
    }

    window.__bootBlockWorld = bootBlockWorld;
    if (typeof window.THREE === "undefined" && window.__threeFallbackLoading) {
        setTimeout(bootBlockWorld, 3000);
    } else {
        bootBlockWorld();
    }
})();
