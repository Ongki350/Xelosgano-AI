package com.example.ai

import android.util.Log
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

class SharedChatServer(
    port: Int = WebChatServer.DEFAULT_PORT,
    private val llamaViewModel: LlamaViewModel
) : NanoHTTPD("0.0.0.0", port) {

    companion object {
        private const val TAG = "SharedChatServer"
    }

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.OPTIONS) {
            return withCors(newFixedLengthResponse(Response.Status.OK, MIME_PLAINTEXT, ""))
        }

        return when (session.uri) {
            "/", "/index.html" -> handleRoot()
            "/send" -> handleSend(session)
            "/messages" -> handleMessages()
            "/status" -> handleStatus()
            else -> withCors(
                newFixedLengthResponse(
                    Response.Status.NOT_FOUND,
                    "application/json",
                    JSONObject().put("error", "Route tidak ditemukan").toString()
                )
            )
        }
    }

    private fun handleRoot(): Response {
        return withCors(
            newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", SHARED_ROOM_HTML)
        )
    }

    private fun handleMessages(): Response {
        val list = SharedChatRepository.getMessages()
        val arr = JSONArray()
        for (msg in list) {
            arr.put(
                JSONObject()
                    .put("sender", msg.sender)
                    .put("text", msg.text)
                    .put("timestamp", msg.timestamp)
                    .put("isAi", msg.isAi)
            )
        }
        val json = JSONObject()
            .put("messages", arr)
            .put("count", list.size)
        return withCors(
            newFixedLengthResponse(Response.Status.OK, "application/json", json.toString())
        )
    }

    private fun handleStatus(): Response {
        val loaded = ModelHandleHolder.handle != 0L
        val json = JSONObject()
            .put("modelLoaded", loaded)
            .put("status", if (loaded) "Model GGUF Siap" else "Model belum dimuat di HP host")
            .put("port", listeningPort)
            .put("messageCount", SharedChatRepository.getMessages().size)
        return withCors(
            newFixedLengthResponse(Response.Status.OK, "application/json", json.toString())
        )
    }

    private fun handleSend(session: IHTTPSession): Response {
        if (session.method != Method.POST) {
            val err = JSONObject().put("error", "Gunakan metode POST untuk /send").toString()
            return withCors(
                newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, "application/json", err)
            )
        }

        return try {
            val bodyFiles = HashMap<String, String>()
            session.parseBody(bodyFiles)
            val rawBody = bodyFiles["postData"] ?: ""
            val reqJson = if (rawBody.isNotBlank()) JSONObject(rawBody) else JSONObject()
            val sender = reqJson.optString("sender", "").trim().ifEmpty { "Teman" }
            val message = reqJson.optString("message", "").trim()

            if (message.isEmpty()) {
                val err = JSONObject().put("error", "Pesan tidak boleh kosong.").toString()
                return withCors(
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "application/json", err)
                )
            }

            SharedChatRepository.addMessage(
                SharedMessage(
                    sender = sender,
                    text = message,
                    timestamp = System.currentTimeMillis(),
                    isAi = false
                )
            )

            if (ModelHandleHolder.handle == 0L) {
                val notice = "Model GGUF belum dimuat di aplikasi host Xelosgano AI."
                SharedChatRepository.addMessage(
                    SharedMessage(
                        sender = "AI",
                        text = notice,
                        timestamp = System.currentTimeMillis(),
                        isAi = true
                    )
                )
                val resp = JSONObject()
                    .put("ok", false)
                    .put("reply", notice)
                    .toString()
                return withCors(
                    newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, "application/json", resp)
                )
            }

            val reply = runBlocking { llamaViewModel.generateForWeb(message) }
            val cleanReply = reply.ifBlank { "(Model tidak menghasilkan teks)" }
            SharedChatRepository.addMessage(
                SharedMessage(
                    sender = "AI",
                    text = cleanReply,
                    timestamp = System.currentTimeMillis(),
                    isAi = true
                )
            )

            val respJson = JSONObject()
                .put("ok", true)
                .put("reply", cleanReply)
                .toString()
            withCors(newFixedLengthResponse(Response.Status.OK, "application/json", respJson))
        } catch (t: Throwable) {
            Log.e(TAG, "Error handling /send", t)
            val errMsg = t.message ?: "Terjadi kesalahan server"
            SharedChatRepository.addMessage(
                SharedMessage(
                    sender = "AI",
                    text = "Error: $errMsg",
                    timestamp = System.currentTimeMillis(),
                    isAi = true
                )
            )
            val errJson = JSONObject()
                .put("ok", false)
                .put("error", errMsg)
                .put("reply", "Error: $errMsg")
                .toString()
            withCors(
                newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "application/json", errJson)
            )
        }
    }

    private fun withCors(response: Response): Response {
        response.addHeader("Access-Control-Allow-Origin", "*")
        response.addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        response.addHeader("Access-Control-Allow-Headers", "Content-Type")
        return response
    }
}

internal val SHARED_ROOM_HTML = """
<!DOCTYPE html>
<html lang="id">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Xelosgano AI - Shared Chat Room</title>
  <style>
    :root {
      --bg: #070b14;
      --card: #0f172a;
      --border: #1e293b;
      --cyan: #00f0ff;
      --magenta: #ff007f;
      --text: #f1f5f9;
      --muted: #94a3b8;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: radial-gradient(circle at top, #131b36, var(--bg) 65%);
      color: var(--text);
      height: 100dvh;
      display: flex;
      flex-direction: column;
    }
    header {
      padding: 12px 16px;
      background: rgba(15, 23, 42, 0.94);
      border-bottom: 1px solid rgba(0, 240, 255, 0.25);
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 10px;
    }
    .brand { font-weight: 700; font-size: 16px; color: var(--cyan); }
    .sub { font-size: 11px; color: var(--muted); }
    .status {
      font-size: 12px;
      padding: 4px 10px;
      border-radius: 999px;
      background: rgba(148, 163, 184, 0.16);
      color: var(--muted);
      white-space: nowrap;
    }
    .status.ready {
      background: rgba(16, 185, 129, 0.18);
      color: #34d399;
      border: 1px solid rgba(52, 211, 153, 0.4);
    }
    .status.warn {
      background: rgba(245, 158, 11, 0.18);
      color: #fbbf24;
      border: 1px solid rgba(251, 191, 36, 0.4);
    }
    .sender-bar {
      padding: 8px 16px;
      background: rgba(15, 23, 42, 0.72);
      border-bottom: 1px solid var(--border);
      display: flex;
      align-items: center;
      gap: 8px;
      max-width: 840px;
      width: 100%;
      margin: 0 auto;
    }
    .sender-bar label { font-size: 12px; color: var(--muted); }
    .sender-bar input {
      flex: 1;
      max-width: 220px;
      padding: 6px 10px;
      border-radius: 8px;
      border: 1px solid var(--border);
      background: #020617;
      color: var(--text);
      font-size: 13px;
    }
    #chatArea {
      flex: 1;
      overflow-y: auto;
      padding: 16px;
      display: flex;
      flex-direction: column;
      gap: 10px;
      max-width: 840px;
      width: 100%;
      margin: 0 auto;
    }
    .empty {
      margin: auto;
      text-align: center;
      color: var(--muted);
      font-size: 14px;
    }
    .msg {
      max-width: 85%;
      padding: 10px 14px;
      border-radius: 14px;
      line-height: 1.45;
      font-size: 14px;
      white-space: pre-wrap;
      word-break: break-word;
    }
    .msg.mine {
      align-self: flex-end;
      background: linear-gradient(135deg, #0284c7, #6366f1);
      color: #fff;
      border-bottom-right-radius: 4px;
    }
    .msg.other {
      align-self: flex-start;
      background: #172036;
      border: 1px solid rgba(255, 0, 127, 0.35);
      border-bottom-left-radius: 4px;
    }
    .msg.ai {
      align-self: flex-start;
      background: var(--card);
      border: 1px solid rgba(0, 240, 255, 0.35);
      border-bottom-left-radius: 4px;
    }
    .meta {
      font-size: 11px;
      font-weight: 700;
      margin-bottom: 4px;
      opacity: 0.85;
      display: flex;
      justify-content: space-between;
      gap: 12px;
    }
    .msg.ai .meta { color: var(--cyan); }
    .msg.other .meta { color: #f472b6; }
    form {
      padding: 10px 16px;
      background: rgba(15, 23, 42, 0.96);
      border-top: 1px solid var(--border);
      display: flex;
      gap: 10px;
      max-width: 840px;
      width: 100%;
      margin: 0 auto;
    }
    #msgInput {
      flex: 1;
      min-height: 46px;
      padding: 10px 14px;
      border-radius: 12px;
      border: 1px solid var(--border);
      background: #020617;
      color: var(--text);
      font-size: 15px;
      outline: none;
    }
    #msgInput:focus { border-color: var(--cyan); }
    button {
      min-height: 46px;
      padding: 0 20px;
      border: none;
      border-radius: 12px;
      background: linear-gradient(135deg, var(--cyan), #3b82f6);
      color: #020617;
      font-weight: 700;
      font-size: 14px;
      cursor: pointer;
    }
    button:disabled { opacity: 0.5; cursor: not-allowed; }
  </style>
</head>
<body>
  <header>
    <div>
      <div class="brand">Xelosgano AI • Shared Room</div>
      <div class="sub">Grup Chat Aplikasi & Web (Sinkron Real-Time)</div>
    </div>
    <div id="statusBadge" class="status">Memeriksa...</div>
  </header>
  <div class="sender-bar">
    <label for="senderInput">Nama Anda:</label>
    <input id="senderInput" type="text" placeholder="Teman" maxlength="24" />
  </div>
  <main id="chatArea">
    <div class="empty">Belum ada pesan di Shared Room. Mulai percakapan!</div>
  </main>
  <form id="chatForm">
    <input id="msgInput" type="text" placeholder="Ketik pesan ke grup..." autocomplete="off" required />
    <button id="sendBtn" type="submit">Kirim</button>
  </form>
  <script>
    const chatArea = document.getElementById('chatArea');
    const chatForm = document.getElementById('chatForm');
    const senderInput = document.getElementById('senderInput');
    const msgInput = document.getElementById('msgInput');
    const sendBtn = document.getElementById('sendBtn');
    const statusBadge = document.getElementById('statusBadge');

    senderInput.value = localStorage.getItem('xelosgano_sender') || 'Teman';
    senderInput.addEventListener('input', () => {
      localStorage.setItem('xelosgano_sender', senderInput.value.trim() || 'Teman');
    });

    let lastRenderedKey = '';

    function formatTime(ts) {
      try {
        const d = new Date(ts);
        return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
      } catch (_) { return ''; }
    }

    function renderMessages(list) {
      const key = JSON.stringify(list);
      if (key === lastRenderedKey) return;
      lastRenderedKey = key;

      const myName = (senderInput.value.trim() || 'Teman').toLowerCase();
      chatArea.innerHTML = '';
      if (!list || list.length === 0) {
        const empty = document.createElement('div');
        empty.className = 'empty';
        empty.textContent = 'Belum ada pesan di Shared Room. Mulai percakapan!';
        chatArea.appendChild(empty);
        return;
      }

      list.forEach(m => {
        const div = document.createElement('div');
        let cls = 'other';
        if (m.isAi) cls = 'ai';
        else if ((m.sender || '').toLowerCase() === myName) cls = 'mine';
        div.className = 'msg ' + cls;

        const meta = document.createElement('div');
        meta.className = 'meta';
        const who = document.createElement('span');
        who.textContent = m.isAi ? '🤖 AI' : (m.sender || 'User');
        const time = document.createElement('span');
        time.textContent = formatTime(m.timestamp);
        meta.appendChild(who);
        meta.appendChild(time);

        const body = document.createElement('div');
        body.textContent = m.text || '';

        div.appendChild(meta);
        div.appendChild(body);
        chatArea.appendChild(div);
      });
      chatArea.scrollTop = chatArea.scrollHeight;
    }

    async function refreshMessages() {
      try {
        const res = await fetch('/messages');
        const data = await res.json();
        renderMessages(data.messages || []);
      } catch (_) {}
    }

    async function refreshStatus() {
      try {
        const res = await fetch('/status');
        const data = await res.json();
        statusBadge.textContent = data.modelLoaded ? 'Model Siap' : 'Model Belum Dimuat';
        statusBadge.className = 'status ' + (data.modelLoaded ? 'ready' : 'warn');
      } catch (_) {
        statusBadge.textContent = 'Offline';
        statusBadge.className = 'status warn';
      }
    }

    chatForm.addEventListener('submit', async (e) => {
      e.preventDefault();
      const text = msgInput.value.trim();
      const sender = senderInput.value.trim() || 'Teman';
      if (!text) return;

      msgInput.value = '';
      msgInput.disabled = true;
      sendBtn.disabled = true;

      try {
        await fetch('/send', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ sender, message: text })
        });
      } catch (err) {
        alert('Gagal mengirim pesan: ' + err.message);
      } finally {
        msgInput.disabled = false;
        sendBtn.disabled = false;
        msgInput.focus();
        await refreshMessages();
        await refreshStatus();
      }
    });

    refreshMessages();
    refreshStatus();
    setInterval(refreshMessages, 1500);
    setInterval(refreshStatus, 6000);
  </script>
</body>
</html>
""".trimIndent()
