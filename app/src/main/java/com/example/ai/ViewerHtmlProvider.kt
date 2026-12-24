package com.example.ai

import android.content.Context

/**
 * ViewerHtmlProvider:
 * Provides viewer.html embedded in the application.
 * Contains:
 * - Responsive screen canvas / video stream container
 * - Interactive pointer event handlers for clicks, taps, and drag/swipes
 * - Accurate coordinate normalization calculating host device native resolution (widthPixels x heightPixels)
 * - Immediate visual tap feedback ripple
 * - Live HUD for Accessibility Status, Coordinates, and Server Latency
 */
object ViewerHtmlProvider {

    fun getViewerHtml(context: Context): String {
        val metrics = context.resources.displayMetrics
        val hostWidth = metrics.widthPixels
        val hostHeight = metrics.heightPixels

        return """
<!DOCTYPE html>
<html lang="id">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
    <title>Xelosgano AI - Remote Control Web Viewer</title>
    <style>
        :root {
            --bg-color: #0A0E17;
            --card-bg: rgba(18, 26, 43, 0.85);
            --neon-cyan: #00F0FF;
            --neon-magenta: #FF0055;
            --neon-green: #00FF66;
            --neon-amber: #FFB703;
            --text-color: #E2E8F0;
        }

        * {
            box-sizing: border-box;
            margin: 0;
            padding: 0;
            user-select: none;
            -webkit-user-select: none;
        }

        body {
            background-color: var(--bg-color);
            color: var(--text-color);
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
            min-height: 100vh;
            display: flex;
            flex-direction: column;
            align-items: center;
            overflow-x: hidden;
        }

        /* Top Bar Header */
        header {
            width: 100%;
            background: rgba(10, 14, 23, 0.95);
            backdrop-filter: blur(12px);
            border-bottom: 1px solid rgba(0, 240, 255, 0.25);
            padding: 12px 20px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            position: sticky;
            top: 0;
            z-index: 100;
        }

        .brand {
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .brand-badge {
            width: 32px;
            height: 32px;
            border-radius: 8px;
            background: linear-gradient(135deg, var(--neon-cyan), var(--neon-magenta));
            display: flex;
            align-items: center;
            justify-content: center;
            font-weight: bold;
            color: #fff;
            font-size: 16px;
            box-shadow: 0 0 10px rgba(0, 240, 255, 0.5);
        }

        .brand-title {
            font-size: 16px;
            font-weight: 700;
            letter-spacing: 0.5px;
            color: #fff;
        }

        .brand-sub {
            font-size: 11px;
            color: var(--neon-cyan);
            font-family: monospace;
        }

        .status-pill {
            display: flex;
            align-items: center;
            gap: 8px;
            background: rgba(255, 255, 255, 0.05);
            padding: 6px 14px;
            border-radius: 20px;
            border: 1px solid rgba(255, 255, 255, 0.1);
            font-size: 12px;
            font-family: monospace;
        }

        .indicator-dot {
            width: 8px;
            height: 8px;
            border-radius: 50%;
            background-color: var(--neon-green);
            box-shadow: 0 0 8px var(--neon-green);
        }

        .indicator-dot.error {
            background-color: var(--neon-magenta);
            box-shadow: 0 0 8px var(--neon-magenta);
        }

        /* Main Workspace Container */
        main {
            flex: 1;
            width: 100%;
            max-width: 1200px;
            padding: 20px;
            display: flex;
            flex-direction: column;
            align-items: center;
            gap: 16px;
        }

        /* Screen Stage */
        .stage-card {
            background: var(--card-bg);
            border: 1px solid rgba(0, 240, 255, 0.3);
            border-radius: 20px;
            padding: 16px;
            box-shadow: 0 8px 32px rgba(0, 0, 0, 0.6);
            display: flex;
            flex-direction: column;
            align-items: center;
            position: relative;
        }

        .viewport-wrapper {
            position: relative;
            background: #000;
            border-radius: 14px;
            overflow: hidden;
            border: 2px solid #1E293B;
            box-shadow: 0 0 20px rgba(0, 0, 0, 0.8);
            cursor: crosshair;
            touch-action: none;
        }

        /* Video / Stream Canvas */
        #screenStream {
            display: block;
            max-height: 70vh;
            width: auto;
            max-width: 100%;
            object-fit: contain;
            background: #0f172a;
        }

        /* Fallback Mock Canvas when stream isn't connected */
        #mockCanvas {
            display: none;
            max-height: 70vh;
            width: auto;
            max-width: 100%;
            background: #0d131f;
        }

        /* Visual Ripple for Tap */
        .tap-ripple {
            position: absolute;
            width: 28px;
            height: 28px;
            border-radius: 50%;
            border: 2px solid var(--neon-cyan);
            background: rgba(0, 240, 255, 0.4);
            transform: translate(-50%, -50%) scale(0);
            pointer-events: none;
            animation: ripple-anim 0.4s ease-out forwards;
            box-shadow: 0 0 12px var(--neon-cyan);
            z-index: 50;
        }

        @keyframes ripple-anim {
            0% {
                transform: translate(-50%, -50%) scale(0.2);
                opacity: 1;
            }
            100% {
                transform: translate(-50%, -50%) scale(2.2);
                opacity: 0;
            }
        }

        /* HUD & Controls Below Stream */
        .hud-bar {
            width: 100%;
            display: flex;
            flex-wrap: wrap;
            justify-content: space-between;
            align-items: center;
            gap: 12px;
            margin-top: 12px;
            font-size: 13px;
        }

        .hud-badge {
            background: rgba(0, 0, 0, 0.4);
            padding: 6px 12px;
            border-radius: 8px;
            border: 1px solid rgba(255, 255, 255, 0.1);
            font-family: monospace;
            color: #94A3B8;
        }

        .hud-badge span {
            color: var(--neon-cyan);
            font-weight: bold;
        }

        .btn-group {
            display: flex;
            gap: 8px;
        }

        .btn {
            background: linear-gradient(135deg, rgba(0, 240, 255, 0.15), rgba(255, 0, 85, 0.15));
            border: 1px solid var(--neon-cyan);
            color: #fff;
            padding: 8px 16px;
            border-radius: 8px;
            font-size: 13px;
            font-weight: 600;
            cursor: pointer;
            transition: all 0.2s;
        }

        .btn:hover {
            background: var(--neon-cyan);
            color: #000;
            box-shadow: 0 0 15px var(--neon-cyan);
        }

        .btn:active {
            transform: scale(0.96);
        }

        /* Warning Banner */
        .alert-banner {
            width: 100%;
            background: rgba(255, 183, 3, 0.15);
            border: 1px solid var(--neon-amber);
            border-radius: 12px;
            padding: 10px 16px;
            font-size: 13px;
            color: #F8FAFC;
            display: none;
            margin-top: 10px;
        }

        .alert-banner strong {
            color: var(--neon-amber);
        }
    </style>
</head>
<body>

    <header>
        <div class="brand">
            <div class="brand-badge">AI</div>
            <div>
                <div class="brand-title">Xelosgano AI Remote Control</div>
                <div class="brand-sub">Cloud Phone • Interactive Viewer</div>
            </div>
        </div>

        <div class="status-pill">
            <div class="indicator-dot" id="serviceDot"></div>
            <span id="serviceText">Mengecek Status...</span>
        </div>
    </header>

    <main>
        <div class="alert-banner" id="accessibilityAlert">
            <strong>⚠️ Peringatan:</strong> AccessibilityService belum aktif di HP Host. Buka <em>Pengaturan HP &gt; Aksesibilitas</em> lalu aktifkan <strong>Xelosgano Remote Control Service</strong> agar sentuhan dapat dieksekusi.
        </div>

        <div class="stage-card">
            <div class="viewport-wrapper" id="viewportWrapper">
                <!-- Video Stream Image/Canvas -->
                <img id="screenStream" src="" alt="Layar HP Host" style="display: none;">
                <canvas id="mockCanvas" width="$hostWidth" height="$hostHeight"></canvas>
            </div>

            <div class="hud-bar">
                <div class="hud-badge">
                    Resolusi Asli: <span id="resText">${hostWidth} x ${hostHeight}</span>
                </div>
                <div class="hud-badge">
                    Koordinat Klik: <span id="coordText">X: - , Y: -</span>
                </div>
                <div class="hud-badge">
                    Respons: <span id="statusText">Siap</span>
                </div>

                <div class="btn-group">
                    <button class="btn" onclick="checkStatus()">🔄 Refresh Status</button>
                    <button class="btn" onclick="sendTestTap()">🎯 Test Tap Pusat</button>
                </div>
            </div>
        </div>
    </main>

    <script>
        // Native Host Resolution from Android context
        let HOST_WIDTH = $hostWidth;
        let HOST_HEIGHT = $hostHeight;

        const viewport = document.getElementById('viewportWrapper');
        const screenStream = document.getElementById('screenStream');
        const mockCanvas = document.getElementById('mockCanvas');
        const coordText = document.getElementById('coordText');
        const statusText = document.getElementById('statusText');
        const serviceDot = document.getElementById('serviceDot');
        const serviceText = document.getElementById('serviceText');
        const alertBanner = document.getElementById('accessibilityAlert');
        const resText = document.getElementById('resText');

        // Draw initial placeholder canvas if live mjpeg/video stream is pending
        function drawMockScreen() {
            const ctx = mockCanvas.getContext('2d');
            mockCanvas.style.display = 'block';

            // Background
            ctx.fillStyle = '#0A0E17';
            ctx.fillRect(0, 0, mockCanvas.width, mockCanvas.height);

            // Grid pattern
            ctx.strokeStyle = 'rgba(0, 240, 255, 0.08)';
            ctx.lineWidth = 2;
            const step = 60;
            for (let x = 0; x < mockCanvas.width; x += step) {
                ctx.beginPath();
                ctx.moveTo(x, 0);
                ctx.lineTo(x, mockCanvas.height);
                ctx.stroke();
            }
            for (let y = 0; y < mockCanvas.height; y += step) {
                ctx.beginPath();
                ctx.moveTo(0, y);
                ctx.lineTo(mockCanvas.width, y);
                ctx.stroke();
            }

            // Center Info Card
            ctx.fillStyle = 'rgba(18, 26, 43, 0.9)';
            ctx.strokeStyle = '#00F0FF';
            ctx.lineWidth = 3;
            const cardW = 600;
            const cardH = 320;
            const cardX = (mockCanvas.width - cardW) / 2;
            const cardY = (mockCanvas.height - cardH) / 2;
            ctx.fillRect(cardX, cardY, cardW, cardH);
            ctx.strokeRect(cardX, cardY, cardW, cardH);

            ctx.fillStyle = '#FFFFFF';
            ctx.font = 'bold 36px sans-serif';
            ctx.textAlign = 'center';
            ctx.fillText('XELOSGANO AI REMOTE CONTROL', mockCanvas.width / 2, cardY + 80);

            ctx.fillStyle = '#00F0FF';
            ctx.font = '24px monospace';
            ctx.fillText('LAYAR SIAP DIKONTROL', mockCanvas.width / 2, cardY + 140);

            ctx.fillStyle = '#94A3B8';
            ctx.font = '20px sans-serif';
            ctx.fillText('Klik / Sentuh area mana saja untuk mengirim tap', mockCanvas.width / 2, cardY + 200);

            ctx.fillStyle = '#FF0055';
            ctx.font = '18px monospace';
            ctx.fillText('Resolusi Host: ' + HOST_WIDTH + ' x ' + HOST_HEIGHT, mockCanvas.width / 2, cardY + 260);
        }

        drawMockScreen();

        // 1. Koordinat X, Y Calculator berdasarkan resolusi asli HP Host
        function calculateHostCoordinates(event) {
            const rect = viewport.getBoundingClientRect();
            const clickClientX = event.clientX;
            const clickClientY = event.clientY;

            // Offset di dalam viewport wrapper (pixels di layar monitor/browser)
            const offsetX = clickClientX - rect.left;
            const offsetY = clickClientY - rect.top;

            // Ukuran element tampilan aktif di browser
            const displayWidth = rect.width;
            const displayHeight = rect.height;

            // Konversi proporsional ke resolusi asli HP Host
            const hostX = Math.round((offsetX / displayWidth) * HOST_WIDTH);
            const hostY = Math.round((offsetY / displayHeight) * HOST_HEIGHT);

            // Clamp batas aman
            const clampedX = Math.max(0, Math.min(HOST_WIDTH, hostX));
            const clampedY = Math.max(0, Math.min(HOST_HEIGHT, hostY));

            return {
                localX: offsetX,
                localY: offsetY,
                hostX: clampedX,
                hostY: clampedY
            };
        }

        // 2. Tampilkan Visual Ripple saat tap
        function spawnRipple(localX, localY) {
            const ripple = document.createElement('div');
            ripple.className = 'tap-ripple';
            ripple.style.left = localX + 'px';
            ripple.style.top = localY + 'px';
            viewport.appendChild(ripple);

            setTimeout(() => {
                ripple.remove();
            }, 450);
        }

        // 3. Kirim Koordinat ke Endpoint POST /tap
        async function sendTap(hostX, hostY, localX, localY) {
            coordText.textContent = 'X: ' + hostX + ', Y: ' + hostY;
            statusText.textContent = 'Mengirim tap...';
            statusText.style.color = 'var(--neon-amber)';

            if (localX !== undefined && localY !== undefined) {
                spawnRipple(localX, localY);
            }

            try {
                const response = await fetch('/tap', {
                    method: 'POST',
                    headers: {
                        'Content-Type': 'application/json'
                    },
                    body: JSON.stringify({
                        x: hostX,
                        y: hostY,
                        durationMs: 50
                    })
                });

                const data = await response.json();
                if (response.ok && data.success) {
                    statusText.textContent = '✓ Tap sukses (' + hostX + ', ' + hostY + ')';
                    statusText.style.color = 'var(--neon-green)';
                } else {
                    statusText.textContent = '✕ ' + (data.message || 'Gagal');
                    statusText.style.color = 'var(--neon-magenta)';
                }
            } catch (err) {
                console.error('Gagal mengirim tap:', err);
                statusText.textContent = '✕ Error koneksi /tap';
                statusText.style.color = 'var(--neon-magenta)';
            }
        }

        // Pointer / Touch Handlers
        let pointerDownTime = 0;
        let pointerDownX = 0;
        let pointerDownY = 0;

        viewport.addEventListener('pointerdown', (e) => {
            pointerDownTime = Date.now();
            const coords = calculateHostCoordinates(e);
            pointerDownX = coords.hostX;
            pointerDownY = coords.hostY;
        });

        viewport.addEventListener('pointerup', (e) => {
            const duration = Date.now() - pointerDownTime;
            const coords = calculateHostCoordinates(e);

            const dx = Math.abs(coords.hostX - pointerDownX);
            const dy = Math.abs(coords.hostY - pointerDownY);

            // Jika pergerakan sedikit (< 30px host), anggap sebagai klik/tap
            if (dx < 30 && dy < 30) {
                sendTap(coords.hostX, coords.hostY, coords.localX, coords.localY);
            } else {
                // Jika digeser, kirim swipe
                sendSwipe(pointerDownX, pointerDownY, coords.hostX, coords.hostY, Math.max(100, duration));
            }
        });

        async function sendSwipe(x1, y1, x2, y2, durationMs) {
            statusText.textContent = 'Mengirim swipe...';
            try {
                const response = await fetch('/swipe', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({
                        startX: x1,
                        startY: y1,
                        endX: x2,
                        endY: y2,
                        durationMs: durationMs
                    })
                });
                const data = await response.json();
                if (data.success) {
                    statusText.textContent = '✓ Swipe selesai';
                    statusText.style.color = 'var(--neon-green)';
                }
            } catch (err) {
                console.error('Error swipe:', err);
            }
        }

        // Test tap pusat
        function sendTestTap() {
            const centerX = Math.round(HOST_WIDTH / 2);
            const centerY = Math.round(HOST_HEIGHT / 2);
            sendTap(centerX, centerY);
        }

        // Cek status server & AccessibilityService
        async function checkStatus() {
            try {
                const res = await fetch('/status');
                if (res.ok) {
                    const data = await res.json();
                    if (data.screenWidth && data.screenHeight) {
                        HOST_WIDTH = data.screenWidth;
                        HOST_HEIGHT = data.screenHeight;
                        resText.textContent = HOST_WIDTH + ' x ' + HOST_HEIGHT;
                        mockCanvas.width = HOST_WIDTH;
                        mockCanvas.height = HOST_HEIGHT;
                        drawMockScreen();
                    }

                    if (data.accessibilityEnabled) {
                        serviceDot.className = 'indicator-dot';
                        serviceText.textContent = 'Aksesibilitas Aktif';
                        alertBanner.style.display = 'none';
                    } else {
                        serviceDot.className = 'indicator-dot error';
                        serviceText.textContent = 'Aksesibilitas Belum Aktif';
                        alertBanner.style.display = 'block';
                    }
                }
            } catch (err) {
                console.warn('Gagal cek status:', err);
                serviceDot.className = 'indicator-dot error';
                serviceText.textContent = 'Server Offline';
            }
        }

        // Periodic heartbeat check
        checkStatus();
        setInterval(checkStatus, 5000);
    </script>
</body>
</html>
        """.trimIndent()
    }
}
