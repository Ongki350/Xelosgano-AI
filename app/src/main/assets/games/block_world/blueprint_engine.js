(function () {
    "use strict";

    // =========================================================================
    // Xelosgano Block World — BlueprintEngine (100% Offline)
    // Supports loading 16 bundled JSON blueprints, rotation (0/90/180/270),
    // material estimation, 3D bounding-box preview, click-to-pick target,
    // and direct voxel placement via Block World's chunk engine.
    // =========================================================================

    const BUILTIN_NAMES = [
        "bridge",
        "church",
        "cobblestone_tower",
        "dirt_shelter",
        "farm_hut",
        "house_5x5",
        "large_house",
        "lighthouse",
        "mine_entrance",
        "small_stone_house",
        "small_wood_house",
        "stone_brick_house",
        "storage_shed",
        "villagerFarm",
        "wall_7x7",
        "watchtower"
    ];

    const BLOCK_ALIASES = {
        grass_block: "grass",
        log: "wood",
        carrots: "carrot",
        wheat_crop: "wheat",
        potatoes: "potato"
    };

    const cache = new Map();
    let pickMode = false;
    let previewMesh = null;
    let previewGroup = null;
    let targetMarker = null;

    function normalizeBlockName(raw) {
        if (raw == null) return "";
        const s = String(raw).trim();
        if (!s) return "";
        return BLOCK_ALIASES[s] || s;
    }

    function normalizeRotation(rot) {
        const n = ((Math.round(Number(rot) || 0) % 360) + 360) % 360;
        if (n === 90 || n === 180 || n === 270) return n;
        return 0;
    }

    function getDimensions(bp) {
        if (!bp || !Array.isArray(bp.blocks)) {
            return { width: 0, height: 0, depth: 0 };
        }
        const height = bp.blocks.length;
        let depth = 0;
        let width = 0;
        for (let y = 0; y < height; y++) {
            const layer = bp.blocks[y];
            if (!Array.isArray(layer)) continue;
            if (layer.length > depth) depth = layer.length;
            for (let z = 0; z < layer.length; z++) {
                const row = layer[z];
                if (Array.isArray(row) && row.length > width) {
                    width = row.length;
                }
            }
        }
        return { width, height, depth };
    }

    function getRotatedFootprint(width, depth, rotation) {
        const r = normalizeRotation(rotation);
        if (r === 90 || r === 270) {
            return { width: depth, depth: width };
        }
        return { width, depth };
    }

    function rotateLocalXZ(x, z, rotation, width, depth) {
        const r = normalizeRotation(rotation);
        if (r === 90) {
            return { rx: depth - 1 - z, rz: x };
        }
        if (r === 180) {
            return { rx: width - 1 - x, rz: depth - 1 - z };
        }
        if (r === 270) {
            return { rx: z, rz: width - 1 - x };
        }
        return { rx: x, rz: z };
    }

    function estimateMaterials(blueprintOrName) {
        const bp = resolveBlueprintSync(blueprintOrName);
        if (!bp || !Array.isArray(bp.blocks)) {
            return {
                success: false,
                error: "Blueprint tidak ditemukan",
                totalBlocks: 0,
                counts: {},
                dimensions: { width: 0, height: 0, depth: 0 }
            };
        }
        const dims = getDimensions(bp);
        const counts = {};
        let totalBlocks = 0;

        for (let y = 0; y < bp.blocks.length; y++) {
            const layer = bp.blocks[y];
            if (!Array.isArray(layer)) continue;
            for (let z = 0; z < layer.length; z++) {
                const row = layer[z];
                if (!Array.isArray(row)) continue;
                for (let x = 0; x < row.length; x++) {
                    const raw = row[x];
                    if (!raw || raw === "air") continue;
                    const name = String(raw).trim();
                    if (!name || name === "air") continue;
                    counts[name] = (counts[name] || 0) + 1;
                    totalBlocks++;
                }
            }
        }

        return {
            success: true,
            name: bp.name || "blueprint",
            description: bp.description || "",
            offset: typeof bp.offset === "number" ? bp.offset : 0,
            dimensions: dims,
            totalBlocks,
            counts
        };
    }

    function registerBlueprint(data) {
        if (!data || typeof data !== "object" || !data.name || !Array.isArray(data.blocks)) {
            return false;
        }
        cache.set(String(data.name), data);
        return true;
    }

    function loadBlueprintSyncXhr(name) {
        try {
            const xhr = new XMLHttpRequest();
            xhr.open("GET", "blueprints/" + encodeURIComponent(name) + ".json", false);
            xhr.send(null);
            if ((xhr.status === 200 || xhr.status === 0) && xhr.responseText) {
                const data = JSON.parse(xhr.responseText);
                if (data && Array.isArray(data.blocks)) {
                    cache.set(name, data);
                    if (data.name) cache.set(String(data.name), data);
                    return data;
                }
            }
        } catch (_e) {}
        return null;
    }

    function loadBlueprint(name) {
        const key = String(name || "").trim();
        if (!key) return Promise.resolve(null);
        if (cache.has(key)) return Promise.resolve(cache.get(key));

        return new Promise((resolve) => {
            try {
                const xhr = new XMLHttpRequest();
                xhr.open("GET", "blueprints/" + encodeURIComponent(key) + ".json", true);
                xhr.onload = function () {
                    if ((xhr.status === 200 || xhr.status === 0) && xhr.responseText) {
                        try {
                            const data = JSON.parse(xhr.responseText);
                            if (data && Array.isArray(data.blocks)) {
                                cache.set(key, data);
                                if (data.name) cache.set(String(data.name), data);
                                resolve(data);
                                return;
                            }
                        } catch (_parseErr) {}
                    }
                    resolve(null);
                };
                xhr.onerror = function () {
                    resolve(null);
                };
                xhr.send(null);
            } catch (_e) {
                resolve(null);
            }
        });
    }

    function resolveBlueprintSync(blueprintOrName) {
        if (!blueprintOrName) return null;
        if (typeof blueprintOrName === "object" && Array.isArray(blueprintOrName.blocks)) {
            if (blueprintOrName.name) cache.set(String(blueprintOrName.name), blueprintOrName);
            return blueprintOrName;
        }
        const key = String(blueprintOrName).trim();
        if (cache.has(key)) return cache.get(key);
        return loadBlueprintSyncXhr(key);
    }

    function getSceneRef() {
        return typeof window.getBlueprintScene === "function" ? window.getBlueprintScene() : null;
    }

    function clearPreview() {
        const scene = getSceneRef();
        if (scene && previewGroup) {
            scene.remove(previewGroup);
            previewGroup.traverse((obj) => {
                if (obj.geometry && typeof obj.geometry.dispose === "function") obj.geometry.dispose();
                if (obj.material && typeof obj.material.dispose === "function") obj.material.dispose();
            });
        }
        previewGroup = null;
        previewMesh = null;
        return { success: true };
    }

    function previewBlueprint(blueprintOrName, targetPos, rotation) {
        const bp = resolveBlueprintSync(blueprintOrName);
        if (!bp) return { success: false, error: "Blueprint tidak ditemukan" };
        if (typeof window.THREE === "undefined") {
            return { success: true, message: "Preview tersedia pada mode 3D" };
        }
        const scene = getSceneRef();
        if (!scene) return { success: false, error: "Scene 3D belum siap" };

        clearPreview();

        const bounds = typeof window.getWorldBounds === "function"
            ? window.getWorldBounds()
            : { worldX: 64, worldY: 32, worldZ: 64, baseY: 52 };

        const rot = normalizeRotation(rotation);
        const dims = getDimensions(bp);
        const fp = getRotatedFootprint(dims.width, dims.depth, rot);
        const offset = typeof bp.offset === "number" ? bp.offset : 0;

        const tx = Math.round(targetPos && typeof targetPos.x === "number" ? targetPos.x : 32);
        const ty = Math.round(targetPos && typeof targetPos.y === "number" ? targetPos.y : (bounds.baseY + 12));
        const tz = Math.round(targetPos && typeof targetPos.z === "number" ? targetPos.z : 32);
        const localY = Math.max(0, ty + offset - bounds.baseY);

        previewGroup = new THREE.Group();

        const boxGeo = new THREE.BoxGeometry(fp.width, dims.height, fp.depth);
        const boxMat = new THREE.MeshBasicMaterial({
            color: 0x00f0ff,
            transparent: true,
            opacity: 0.2,
            depthWrite: false
        });
        previewMesh = new THREE.Mesh(boxGeo, boxMat);
        previewMesh.position.set(
            tx + fp.width * 0.5 - 0.5,
            localY + dims.height * 0.5 - 0.5,
            tz + fp.depth * 0.5 - 0.5
        );
        previewGroup.add(previewMesh);

        const edges = new THREE.EdgesGeometry(boxGeo);
        const lineMat = new THREE.LineBasicMaterial({ color: 0x00f0ff });
        const wire = new THREE.LineSegments(edges, lineMat);
        wire.position.copy(previewMesh.position);
        previewGroup.add(wire);

        // Origin pin marker (bright amber cube at corner anchor)
        const pinGeo = new THREE.BoxGeometry(0.9, 0.9, 0.9);
        const pinMat = new THREE.MeshBasicMaterial({ color: 0xffb800, transparent: true, opacity: 0.85 });
        const pin = new THREE.Mesh(pinGeo, pinMat);
        pin.position.set(tx, Math.max(0, ty - bounds.baseY) + 0.1, tz);
        previewGroup.add(pin);

        // Direction arrow on ground to indicate front rotation
        const arrowLen = Math.max(2, Math.min(4, Math.min(fp.width, fp.depth) * 0.6));
        const dirVec = rot === 90
            ? [1, 0]
            : rot === 180
                ? [0, -1]
                : rot === 270
                    ? [-1, 0]
                    : [0, 1];
        const arrowGeo = new THREE.BoxGeometry(
            dirVec[0] !== 0 ? arrowLen : 0.45,
            0.25,
            dirVec[1] !== 0 ? arrowLen : 0.45
        );
        const arrowMat = new THREE.MeshBasicMaterial({ color: 0x22c55e });
        const arrow = new THREE.Mesh(arrowGeo, arrowMat);
        arrow.position.set(
            previewMesh.position.x + dirVec[0] * (fp.width * 0.5 + arrowLen * 0.5),
            localY + 0.2,
            previewMesh.position.z + dirVec[1] * (fp.depth * 0.5 + arrowLen * 0.5)
        );
        previewGroup.add(arrow);

        scene.add(previewGroup);

        // Focus camera nicely near the preview if helper exists
        if (typeof window.focusCameraOnTarget === "function") {
            window.focusCameraOnTarget(previewMesh.position.x, localY + dims.height * 0.35, previewMesh.position.z);
        }

        return {
            success: true,
            name: bp.name,
            rotation: rot,
            origin: { x: tx, y: ty, z: tz },
            footprint: fp,
            height: dims.height,
            msg: `Preview ${bp.name} (${fp.width}×${dims.height}×${fp.depth}) @ (${tx},${ty},${tz}) rot ${rot}°`
        };
    }

    function showTargetMarker(pos) {
        if (typeof window.THREE === "undefined") return;
        const scene = getSceneRef();
        if (!scene) return;
        const bounds = typeof window.getWorldBounds === "function"
            ? window.getWorldBounds()
            : { worldX: 64, worldY: 32, worldZ: 64, baseY: 52 };
        if (targetMarker) {
            scene.remove(targetMarker);
            targetMarker.geometry.dispose();
            targetMarker.material.dispose();
            targetMarker = null;
        }
        const geo = new THREE.BoxGeometry(1.08, 1.08, 1.08);
        const mat = new THREE.MeshBasicMaterial({
            color: 0xffb800,
            wireframe: true
        });
        targetMarker = new THREE.Mesh(geo, mat);
        targetMarker.position.set(Math.round(pos.x), Math.round(pos.y) - bounds.baseY, Math.round(pos.z));
        scene.add(targetMarker);
    }

    function applyBlueprint(blueprintOrName, targetPos, rotation, options) {
        const bp = resolveBlueprintSync(blueprintOrName);
        if (!bp || !Array.isArray(bp.blocks)) {
            return {
                success: false,
                error: `Blueprint '${String(blueprintOrName)}' tidak ditemukan`
            };
        }
        if (typeof window.setWorldBlock !== "function") {
            return {
                success: false,
                error: "World engine belum siap"
            };
        }

        const bounds = typeof window.getWorldBounds === "function"
            ? window.getWorldBounds()
            : { worldX: 64, worldY: 32, worldZ: 64, baseY: 52 };

        const rot = normalizeRotation(rotation);
        const dims = getDimensions(bp);
        const offset = typeof bp.offset === "number" ? bp.offset : 0;
        const opts = options && typeof options === "object" ? options : {};
        const clearAir = opts.clearAir !== false;

        const tx = Math.round(targetPos && typeof targetPos.x === "number" ? targetPos.x : 32);
        const ty = Math.round(targetPos && typeof targetPos.y === "number" ? targetPos.y : (bounds.baseY + 12));
        const tz = Math.round(targetPos && typeof targetPos.z === "number" ? targetPos.z : 32);

        // Keep floor base within valid world height if offset pushes bottom under bedrock
        const rawBaseWy = ty + offset;
        const minWy = bounds.baseY;
        const maxWy = bounds.baseY + bounds.worldY - 1;
        const baseWy = rawBaseWy < minWy ? minWy : rawBaseWy;

        let placed = 0;
        let cleared = 0;
        let skipped = 0;
        let outOfBounds = 0;
        const materialsUsed = {};

        for (let y = 0; y < bp.blocks.length; y++) {
            const layer = bp.blocks[y];
            if (!Array.isArray(layer)) continue;
            const wy = baseWy + y;
            if (wy < minWy || wy > maxWy) {
                for (let z = 0; z < layer.length; z++) {
                    const row = layer[z];
                    if (!Array.isArray(row)) continue;
                    for (let x = 0; x < row.length; x++) {
                        if (row[x] && row[x] !== "air") outOfBounds++;
                    }
                }
                continue;
            }
            for (let z = 0; z < layer.length; z++) {
                const row = layer[z];
                if (!Array.isArray(row)) continue;
                for (let x = 0; x < row.length; x++) {
                    const raw = row[x];
                    if (raw == null || raw === "") {
                        skipped++;
                        continue;
                    }
                    const { rx, rz } = rotateLocalXZ(x, z, rot, dims.width, dims.depth);
                    const wx = tx + rx;
                    const wz = tz + rz;
                    if (wx < 0 || wx >= bounds.worldX || wz < 0 || wz >= bounds.worldZ) {
                        if (raw !== "air") outOfBounds++;
                        continue;
                    }
                    if (raw === "air") {
                        if (clearAir) {
                            window.setWorldBlock(wx, wy, wz, "air");
                            cleared++;
                        } else {
                            skipped++;
                        }
                        continue;
                    }
                    const mapped = normalizeBlockName(raw);
                    const ok = window.setWorldBlock(wx, wy, wz, mapped);
                    if (ok) {
                        placed++;
                        materialsUsed[raw] = (materialsUsed[raw] || 0) + 1;
                    } else {
                        outOfBounds++;
                    }
                }
            }
        }

        // Remove preview box after building so user sees the fresh structure cleanly
        clearPreview();

        // Force chunk geometry refresh so structure appears immediately
        if (typeof window.rebuildDirtyChunksNow === "function") {
            window.rebuildDirtyChunksNow();
        }

        const fp = getRotatedFootprint(dims.width, dims.depth, rot);
        const msg = outOfBounds > 0
            ? `Berhasil bangun ${bp.name} (${placed} blok, ${outOfBounds} di luar batas map) di (${tx},${ty},${tz}) rot ${rot}°`
            : `Berhasil bangun ${bp.name} (${placed} blok, ${fp.width}×${dims.height}×${fp.depth}) di (${tx},${ty},${tz}) rot ${rot}°`;

        if (typeof window.setLastAction === "function") {
            window.setLastAction(msg);
        }
        if (typeof window.pushGameState === "function") {
            window.pushGameState();
        }

        return {
            success: true,
            name: bp.name,
            rotation: rot,
            origin: { x: tx, y: ty, z: tz },
            baseY: baseWy,
            footprint: fp,
            placed,
            cleared,
            skipped,
            outOfBounds,
            materialsUsed,
            msg
        };
    }

    function setPickMode(enabled) {
        pickMode = Boolean(enabled);
        const badge = document.getElementById("pick-mode-badge");
        if (badge) {
            badge.style.display = pickMode ? "block" : "none";
        }
        if (typeof window.setLastAction === "function" && pickMode) {
            window.setLastAction("Mode pilih posisi Blueprint: ketuk blok di dunia");
        }
        return { success: true, pickMode };
    }

    function isPickMode() {
        return pickMode;
    }

    function notifyPicked(x, y, z) {
        const px = Math.round(x);
        const py = Math.round(y);
        const pz = Math.round(z);
        pickMode = false;
        const badge = document.getElementById("pick-mode-badge");
        if (badge) badge.style.display = "none";
        showTargetMarker({ x: px, y: py, z: pz });
        if (typeof window.setLastAction === "function") {
            window.setLastAction(`Target Blueprint dipilih: (${px}, ${py}, ${pz})`);
        }
        if (window.Android && typeof window.Android.onTargetPicked === "function") {
            try {
                window.Android.onTargetPicked(px, py, pz);
            } catch (_e) {}
        }
        return { x: px, y: py, z: pz };
    }

    window.BlueprintEngine = {
        listBlueprints: function () { return BUILTIN_NAMES.slice(); },
        registerBlueprint,
        loadBlueprint,
        estimateMaterials,
        getDimensions,
        getRotatedFootprint,
        rotateLocalXZ,
        previewBlueprint,
        clearPreview,
        showTargetMarker,
        applyBlueprint,
        setPickMode,
        isPickMode,
        notifyPicked
    };
})();
