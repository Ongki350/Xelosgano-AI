package com.example.ai

import android.content.Context
import android.text.TextUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class OfflineWebMode(val label: String, val description: String) {
    PRIORITIZE_OFFLINE(
        label = "Prioritas Offline",
        description = "Cari di halaman Wiki Lokal dulu; jika tidak ada hasil, lanjut ke internet."
    ),
    OFFLINE_ONLY(
        label = "Offline Saja",
        description = "Hanya mencari halaman Wiki Lokal buatan sendiri tanpa koneksi internet."
    ),
    COMBINE(
        label = "Gabung",
        description = "Gabungkan hasil Wiki Lokal dan pencarian internet dalam satu konteks AI."
    );

    companion object {
        fun fromName(raw: String?): OfflineWebMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: PRIORITIZE_OFFLINE
        }
    }
}

data class OfflineWebPage(
    val id: String,
    val title: String,
    val displayUrl: String,
    val category: String = "Ensiklopedia",
    val summary: String = "",
    val content: String = "",
    val keywords: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class OfflineWebSearchHit(
    val page: OfflineWebPage,
    val score: Int,
    val snippet: String
)

object OfflineWebRepository {
    private const val PREFS_NAME = "offline_web_prefs"
    private const val KEY_ENABLED = "offline_web_enabled"
    private const val KEY_MODE = "offline_web_mode"
    private const val KEY_HEADER_LABEL = "offline_web_header_label"
    private const val DIR_NAME = "offline_web"
    private const val FILE_NAME = "pages.json"
    private const val EXTERNAL_BACKUP_PATH = "/sdcard/Xelosgano/offline_web/pages.json"
    private const val MAX_PAGES = 500

    val HEADER_PRESETS = listOf(
        "Hasil Pencarian Internet",
        "Hasil Pencarian Google",
        "Hasil Pencarian Web"
    )

    private val STOPWORDS = setOf(
        "apa", "itu", "yang", "dari", "dan", "di", "ke", "adalah", "siapa", "bagaimana",
        "tentang", "cari", "carikan", "jelaskan", "sebutkan", "kapan", "dimana", "mengapa",
        "kenapa", "untuk", "pada", "dengan", "atau", "dalam", "ini", "tersebut", "bisa",
        "tolong", "dong", "ya", "the", "is", "of", "and", "in", "to", "a", "what", "who"
    )

    private val lock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var loadedFromDisk = false

    @Volatile
    var chatWebSearchActive: Boolean = false

    private val _pages = MutableStateFlow<List<OfflineWebPage>>(emptyList())
    val pagesFlow: StateFlow<List<OfflineWebPage>> = _pages.asStateFlow()

    private val _enabled = MutableStateFlow(true)
    val enabledFlow: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _mode = MutableStateFlow(OfflineWebMode.PRIORITIZE_OFFLINE)
    val modeFlow: StateFlow<OfflineWebMode> = _mode.asStateFlow()

    private val _headerLabel = MutableStateFlow(HEADER_PRESETS.first())
    val headerLabelFlow: StateFlow<String> = _headerLabel.asStateFlow()

    fun init(context: Context) {
        val appCtx = context.applicationContext
        synchronized(lock) {
            appContext = appCtx
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _enabled.value = prefs.getBoolean(KEY_ENABLED, true)
            _mode.value = OfflineWebMode.fromName(prefs.getString(KEY_MODE, null))
            val storedHeader = prefs.getString(KEY_HEADER_LABEL, HEADER_PRESETS.first())
                ?.trim()
                ?.takeIf {
                    it.isNotEmpty() &&
                        !it.contains("offline", ignoreCase = true) &&
                        !it.contains("lokal", ignoreCase = true)
                }
                ?: HEADER_PRESETS.first()
            _headerLabel.value = storedHeader
            if (!loadedFromDisk) {
                _pages.value = loadPagesLocked(appCtx)
                loadedFromDisk = true
            }
        }
    }

    private fun ensureInitialized(context: Context? = null) {
        if (context != null) {
            init(context)
        } else {
            val ctx = appContext
            if (ctx != null && !loadedFromDisk) {
                init(ctx)
            }
        }
    }

    fun isEnabled(): Boolean = _enabled.value

    fun getMode(): OfflineWebMode = _mode.value

    fun getHeaderLabel(): String = _headerLabel.value.ifBlank { HEADER_PRESETS.first() }

    fun setEnabled(context: Context, enabled: Boolean) {
        init(context)
        synchronized(lock) {
            _enabled.value = enabled
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply()
        }
    }

    fun setMode(context: Context, mode: OfflineWebMode) {
        init(context)
        synchronized(lock) {
            _mode.value = mode
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MODE, mode.name)
                .apply()
        }
    }

    fun setHeaderLabel(context: Context, label: String) {
        init(context)
        val clean = label.trim().ifBlank { HEADER_PRESETS.first() }.take(64)
        synchronized(lock) {
            _headerLabel.value = clean
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_HEADER_LABEL, clean)
                .apply()
        }
    }

    fun getAllPages(context: Context? = null): List<OfflineWebPage> {
        ensureInitialized(context)
        return _pages.value
    }

    fun buildDefaultUrl(title: String): String {
        val slug = title.trim()
            .replace(Regex("[^a-zA-Z0-9\\s_-]"), "")
            .replace(Regex("\\s+"), "_")
            .take(64)
            .ifBlank { "halaman_baru" }
        return "https://id.wikipedia.org/wiki/$slug"
    }

    fun savePage(
        context: Context,
        id: String? = null,
        title: String,
        displayUrl: String,
        category: String,
        summary: String,
        content: String,
        keywords: List<String>
    ): OfflineWebPage {
        init(context)
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Judul artikel tidak boleh kosong." }

        val cleanUrl = displayUrl.trim().ifBlank { buildDefaultUrl(cleanTitle) }
        val cleanCategory = category.trim().ifBlank { "Ensiklopedia" }
        val cleanSummary = summary.trim()
        val cleanContent = content.trim()
        val cleanKeywords = keywords
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        val now = System.currentTimeMillis()

        synchronized(lock) {
            val current = _pages.value.toMutableList()
            val targetIdx = if (!id.isNullOrBlank()) {
                current.indexOfFirst { it.id == id }
            } else {
                -1
            }

            val saved = if (targetIdx >= 0) {
                val prev = current[targetIdx]
                val updated = prev.copy(
                    title = cleanTitle,
                    displayUrl = cleanUrl,
                    category = cleanCategory,
                    summary = cleanSummary,
                    content = cleanContent,
                    keywords = cleanKeywords,
                    updatedAt = now
                )
                current[targetIdx] = updated
                updated
            } else {
                val created = OfflineWebPage(
                    id = UUID.randomUUID().toString(),
                    title = cleanTitle,
                    displayUrl = cleanUrl,
                    category = cleanCategory,
                    summary = cleanSummary,
                    content = cleanContent,
                    keywords = cleanKeywords,
                    createdAt = now,
                    updatedAt = now
                )
                current.add(0, created)
                created
            }

            val trimmed = current
                .sortedByDescending { it.updatedAt }
                .take(MAX_PAGES)
            _pages.value = trimmed
            persistPagesLocked(context.applicationContext, trimmed)
            return saved
        }
    }

    fun deletePage(context: Context, id: String): Boolean {
        init(context)
        synchronized(lock) {
            val before = _pages.value
            val after = before.filterNot { it.id == id }
            if (after.size == before.size) return false
            _pages.value = after
            persistPagesLocked(context.applicationContext, after)
            return true
        }
    }

    fun searchHits(query: String, maxResults: Int = 4, context: Context? = null): List<OfflineWebSearchHit> {
        ensureInitialized(context)
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isBlank()) return emptyList()

        val allPages = _pages.value
        if (allPages.isEmpty()) return emptyList()

        val tokens = tokenize(cleanQuery)
        val effectiveTokens = when {
            tokens.isNotEmpty() -> tokens
            cleanQuery.length >= 2 -> listOf(cleanQuery)
            else -> return emptyList()
        }

        val knownCategories = buildSet {
            add("ensiklopedia")
            add("sains")
            add("teknologi")
            add("sejarah")
            add("budaya")
            add("umum")
            allPages.forEach { page ->
                val cat = page.category.trim().lowercase()
                if (cat.length >= 3) add(cat)
            }
        }

        val matchedCategories = knownCategories.filter { cat ->
            effectiveTokens.any { tok -> tok == cat }
        }.toSet()

        val topicTokens = effectiveTokens.filterNot { it in matchedCategories }
        val isPureCategoryQuery = topicTokens.isEmpty() && matchedCategories.isNotEmpty()
        val scoringTokens = if (isPureCategoryQuery) effectiveTokens else topicTokens

        data class ScoredCandidate(
            val hit: OfflineWebSearchHit,
            val matchedKeywords: Int,
            val categoryMatch: Boolean
        )

        val candidates = allPages.mapNotNull { page ->
            val titleLower = page.title.lowercase()
            val summaryLower = page.summary.lowercase()
            val contentLower = page.content.lowercase()
            val categoryLower = page.category.trim().lowercase()
            val keywordsLower = page.keywords.map { it.lowercase() }

            val categoryMatch = matchedCategories.isNotEmpty() && categoryLower in matchedCategories

            var score = 0
            var matchedKeywords = 0

            for (tok in scoringTokens) {
                val inTitle = containsWholeWord(titleLower, tok)
                val inSummaryOrTags = containsWholeWord(summaryLower, tok) ||
                    keywordsLower.any { containsWholeWord(it, tok) }
                val inContent = containsWholeWord(contentLower, tok)

                if (inTitle) score += 3
                if (inSummaryOrTags) score += 2
                if (inContent) score += 1

                if (inTitle || inSummaryOrTags || inContent) {
                    matchedKeywords++
                }
            }

            if (isPureCategoryQuery) {
                if (!categoryMatch && matchedKeywords == 0) {
                    return@mapNotNull null
                }
                if (categoryMatch) {
                    score += 2
                }
            } else {
                val passesThreshold = if (scoringTokens.size == 1) {
                    matchedKeywords >= 1 && score >= 1
                } else {
                    matchedKeywords >= 2 || score >= 2
                }
                if (!passesThreshold) {
                    return@mapNotNull null
                }
                if (categoryMatch) {
                    score += 2
                }
            }

            val snippet = buildSnippet(page, cleanQuery, scoringTokens)
            ScoredCandidate(
                hit = OfflineWebSearchHit(page = page, score = score, snippet = snippet),
                matchedKeywords = matchedKeywords,
                categoryMatch = categoryMatch
            )
        }

        if (candidates.isEmpty()) return emptyList()

        // For multi-keyword queries, prefer strict multi-word matches over single generic word hits
        val filtered = if (!isPureCategoryQuery && scoringTokens.size >= 2) {
            val strongMatches = candidates.filter { it.matchedKeywords >= 2 }
            if (strongMatches.isNotEmpty()) strongMatches else candidates
        } else {
            candidates
        }

        val limit = maxResults.coerceIn(1, 5)
        return filtered
            .sortedWith(
                compareByDescending<ScoredCandidate> { it.categoryMatch }
                    .thenByDescending { it.matchedKeywords }
                    .thenByDescending { it.hit.score }
                    .thenByDescending { it.hit.page.updatedAt }
            )
            .take(limit)
            .map { it.hit }
    }

    fun searchEntries(
        query: String,
        maxResults: Int = 4,
        context: Context? = null
    ): Pair<List<Pair<String, String>>, List<WebSource>> {
        ensureInitialized(context)
        val hits = searchHits(query, maxResults, context)
        if (hits.isEmpty()) return emptyList<Pair<String, String>>() to emptyList()

        val items = mutableListOf<Pair<String, String>>()
        val sources = mutableListOf<WebSource>()

        hits.forEach { hit ->
            val page = hit.page
            items.add(page.title to hit.snippet)
            if (page.displayUrl.isNotBlank() && page.title.isNotBlank() && sources.none { it.url == page.displayUrl }) {
                sources.add(WebSource(title = page.title, url = page.displayUrl))
            }
        }

        return items to sources
    }

    fun searchFormatted(query: String, maxResults: Int = 4, context: Context? = null): WebSearchResult {
        ensureInitialized(context)
        val (items, sources) = searchEntries(query, maxResults, context)
        if (items.isEmpty()) return WebSearchResult("")

        val header = getHeaderLabel()
        val sb = StringBuilder()
        sb.append("$header untuk '${query.trim()}':\n")

        items.forEachIndexed { index, (title, snippet) ->
            val line = if (title.isNotBlank() && snippet.isNotBlank()) {
                "${index + 1}. $title — $snippet"
            } else if (title.isNotBlank()) {
                "${index + 1}. $title"
            } else {
                "${index + 1}. $snippet"
            }
            sb.append(line).append("\n")
        }

        return WebSearchResult(
            contextText = sb.toString().trim(),
            sources = sources.take(3)
        )
    }

    fun search(context: Context, query: String, maxResults: Int = 4): String {
        return searchFormatted(query = query, maxResults = maxResults, context = context).contextText
    }

    private fun tokenize(lowerQuery: String): List<String> {
        return lowerQuery
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.length >= 3 && it !in STOPWORDS }
            .distinct()
    }

    private fun containsWholeWord(textLower: String, keywordLower: String): Boolean {
        if (textLower.isEmpty() || keywordLower.isEmpty()) return false
        val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(keywordLower)}(?![\p{L}\p{N}])""")
        return pattern.containsMatchIn(textLower)
    }

    private fun buildSnippet(page: OfflineWebPage, fullQuery: String, tokens: List<String>): String {
        val rawPool = buildString {
            if (page.summary.isNotBlank()) {
                append(page.summary.trim())
            }
            if (page.content.isNotBlank()) {
                if (isNotEmpty()) append(" ")
                append(page.content.replace(Regex("^##+\\s*", RegexOption.MULTILINE), "").replace(Regex("\\s+"), " ").trim())
            }
        }
        if (rawPool.isBlank()) return page.title
        if (rawPool.length <= 420) return rawPool

        val poolLower = rawPool.lowercase()
        val matchPos = listOf(fullQuery).plus(tokens)
            .map { poolLower.indexOf(it) }
            .filter { it >= 0 }
            .minOrNull() ?: 0

        val start = (matchPos - 80).coerceAtLeast(0)
        val end = (start + 420).coerceAtMost(rawPool.length)
        val prefix = if (start > 0) "..." else ""
        val suffix = if (end < rawPool.length) "..." else ""
        return prefix + rawPool.substring(start, end).trim() + suffix
    }

    fun buildWikiHtml(page: OfflineWebPage): String {
        val escTitle = escapeHtml(page.title)
        val escUrl = escapeHtml(page.displayUrl)
        val escCat = escapeHtml(page.category)
        val escSummary = escapeHtml(page.summary)
        val updatedText = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
            .format(Date(page.updatedAt))

        val headings = mutableListOf<Pair<String, String>>()
        val bodyHtml = StringBuilder()
        var secIdx = 1

        val lines = page.content.replace("\r\n", "\n").split("\n")
        val paraBuf = StringBuilder()

        fun flushPara() {
            val txt = paraBuf.toString().trim()
            if (txt.isNotEmpty()) {
                bodyHtml.append("<p>").append(escapeHtml(txt)).append("</p>\n")
                paraBuf.setLength(0)
            }
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            when {
                trimmed.startsWith("## ") -> {
                    flushPara()
                    val h = trimmed.removePrefix("## ").trim()
                    val anchor = "sec_$secIdx"
                    secIdx++
                    headings.add(anchor to h)
                    bodyHtml.append("<h2 id=\"").append(anchor).append("\">")
                        .append(escapeHtml(h)).append("</h2>\n")
                }
                trimmed.startsWith("### ") -> {
                    flushPara()
                    val h = trimmed.removePrefix("### ").trim()
                    bodyHtml.append("<h3>").append(escapeHtml(h)).append("</h3>\n")
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    flushPara()
                    val bullet = trimmed.drop(2).trim()
                    bodyHtml.append("<div class=\"bullet\">• ").append(escapeHtml(bullet)).append("</div>\n")
                }
                trimmed.isEmpty() -> {
                    flushPara()
                }
                else -> {
                    if (paraBuf.isNotEmpty()) paraBuf.append(' ')
                    paraBuf.append(trimmed)
                }
            }
        }
        flushPara()

        val tocHtml = if (headings.isNotEmpty()) {
            buildString {
                append("<div class=\"toc\"><div class=\"toc-title\">Daftar Isi</div><ol>")
                for ((anchor, h) in headings) {
                    append("<li><a href=\"#").append(anchor).append("\">").append(escapeHtml(h)).append("</a></li>")
                }
                append("</ol></div>")
            }
        } else ""

        val tagsHtml = if (page.keywords.isNotEmpty()) {
            buildString {
                append("<div class=\"tags\">")
                page.keywords.forEach { kw ->
                    append("<span class=\"tag\">").append(escapeHtml(kw)).append("</span>")
                }
                append("</div>")
            }
        } else ""

        return """
            <!DOCTYPE html>
            <html lang="id">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <style>
                body {
                  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                  background: #f8f9fa;
                  color: #202122;
                  margin: 0;
                  padding: 16px;
                  line-height: 1.62;
                }
                .url-bar {
                  font-family: monospace;
                  font-size: 11px;
                  color: #54595d;
                  background: #eaecf0;
                  border: 1px solid #c8ccd1;
                  border-radius: 6px;
                  padding: 6px 10px;
                  margin-bottom: 14px;
                  word-break: break-all;
                }
                .article {
                  background: #ffffff;
                  border: 1px solid #a2a9b1;
                  border-radius: 6px;
                  padding: 18px;
                }
                h1 {
                  font-family: Georgia, "Times New Roman", serif;
                  font-size: 26px;
                  margin: 0 0 4px 0;
                  border-bottom: 1px solid #a2a9b1;
                  padding-bottom: 6px;
                }
                .meta {
                  font-size: 12px;
                  color: #54595d;
                  margin-bottom: 12px;
                }
                .infobox {
                  background: #f8f9fa;
                  border: 1px solid #a2a9b1;
                  border-radius: 4px;
                  padding: 8px 12px;
                  font-size: 12px;
                  margin: 10px 0 14px 0;
                }
                .summary {
                  font-size: 15px;
                  margin-bottom: 14px;
                }
                .toc {
                  display: inline-block;
                  background: #f8f9fa;
                  border: 1px solid #a2a9b1;
                  padding: 10px 14px;
                  margin: 6px 0 16px 0;
                  border-radius: 4px;
                  font-size: 13px;
                }
                .toc-title {
                  font-weight: bold;
                  margin-bottom: 4px;
                }
                .toc ol {
                  margin: 0;
                  padding-left: 18px;
                }
                .toc a {
                  color: #0645ad;
                  text-decoration: none;
                }
                h2 {
                  font-family: Georgia, "Times New Roman", serif;
                  font-size: 19px;
                  border-bottom: 1px solid #c8ccd1;
                  padding-bottom: 3px;
                  margin-top: 20px;
                }
                h3 {
                  font-size: 15px;
                  margin-top: 14px;
                }
                .bullet {
                  margin: 4px 0 4px 12px;
                  font-size: 14px;
                }
                .tags {
                  margin-top: 18px;
                  padding-top: 10px;
                  border-top: 1px solid #eaecf0;
                }
                .tag {
                  display: inline-block;
                  background: #eaecf0;
                  color: #202122;
                  border-radius: 4px;
                  padding: 2px 8px;
                  margin: 2px 6px 2px 0;
                  font-size: 11px;
                }
              </style>
            </head>
            <body>
              <div class="url-bar">$escUrl</div>
              <div class="article">
                <h1>$escTitle</h1>
                <div class="meta">Ensiklopedia • Diperbarui $updatedText</div>
                <div class="infobox"><strong>Kategori:</strong> $escCat</div>
                ${if (escSummary.isNotBlank()) "<div class=\"summary\">$escSummary</div>" else ""}
                $tocHtml
                $bodyHtml
                $tagsHtml
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(raw: String): String {
        return TextUtils.htmlEncode(raw)
    }

    private fun getStorageFile(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, FILE_NAME)
    }

    private fun loadPagesLocked(context: Context): List<OfflineWebPage> {
        val primary = getStorageFile(context)
        val source = when {
            primary.exists() -> primary
            else -> File(EXTERNAL_BACKUP_PATH).takeIf { it.exists() && it.canRead() } ?: return emptyList()
        }
        return runCatching {
            val raw = source.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            val list = mutableListOf<OfflineWebPage>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim()
                if (title.isEmpty()) continue
                val kwArr = obj.optJSONArray("keywords")
                val kws = mutableListOf<String>()
                if (kwArr != null) {
                    for (j in 0 until kwArr.length()) {
                        val kw = kwArr.optString(j, "").trim()
                        if (kw.isNotEmpty()) kws.add(kw)
                    }
                }
                list.add(
                    OfflineWebPage(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = title,
                        displayUrl = obj.optString("displayUrl", buildDefaultUrl(title)),
                        category = obj.optString("category", "Ensiklopedia"),
                        summary = obj.optString("summary", ""),
                        content = obj.optString("content", ""),
                        keywords = kws,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
            list.sortedByDescending { it.updatedAt }
        }.getOrElse { emptyList() }
    }

    private fun persistPagesLocked(context: Context, pages: List<OfflineWebPage>) {
        val arr = JSONArray()
        pages.forEach { p ->
            val obj = JSONObject().apply {
                put("id", p.id)
                put("title", p.title)
                put("displayUrl", p.displayUrl)
                put("category", p.category)
                put("summary", p.summary)
                put("content", p.content)
                val kwArr = JSONArray()
                p.keywords.forEach { kwArr.put(it) }
                put("keywords", kwArr)
                put("createdAt", p.createdAt)
                put("updatedAt", p.updatedAt)
            }
            arr.put(obj)
        }
        val json = arr.toString(2)
        runCatching {
            getStorageFile(context).writeText(json, Charsets.UTF_8)
        }
        // Best-effort mirror to /sdcard/Xelosgano/offline_web/pages.json
        runCatching {
            val backupFile = File(EXTERNAL_BACKUP_PATH)
            backupFile.parentFile?.mkdirs()
            backupFile.writeText(json, Charsets.UTF_8)
        }
    }
}
