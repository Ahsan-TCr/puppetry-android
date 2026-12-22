package {{PACKAGE_NAME}}.utils

import {{PACKAGE_NAME}}.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class GitHubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0L,
    val sha256Digest: String? = null
)

data class GitHubReleaseResult(
    val tagName: String = "",
    val version: String,
    val releaseName: String = "",
    val releaseDate: String,
    val downloadUrl: String?,
    val apkAssetName: String? = null,
    val apkSizeBytes: Long = 0L,
    val sha256Digest: String? = null,
    val checksumAssetUrl: String? = null,
    val releasePageUrl: String?,
    val highlights: List<String>,
    val rawReleaseNotes: String = ""
)

sealed class GitHubReleaseFetchResult {
    data class Success(val release: GitHubReleaseResult) : GitHubReleaseFetchResult()
    data class Failure(val message: String, val httpCode: Int? = null) : GitHubReleaseFetchResult()
}

/**
 * Checks GitHub Releases for the latest {{APP_NAME}} APK release.
 * Uses HTTP ETag caching against api.github.com and automatically falls back to
 * rate-limit-free GitHub Web endpoints (`/releases/latest`, `/releases/expanded_assets/...`,
 * and `/releases.atom`) whenever the REST API hits HTTP 403/429 rate limits.
 */
object GitHubReleaseChecker {

    private val semanticVersionRegex = Regex("""(?<![+\d.])(\d+\.\d+\.\d+(?:\.\d+)?)""")
    private val fallbackVersionRegex = Regex("""(?<![+\d.])(\d+\.\d+)""")
    private val labeledSha256Regex = Regex("""(?i)(?:sha-?256|checksum|digest)\s*[:=\s]+\s*`?([0-9a-f]{64})`?""")
    private val standaloneSha256Regex = Regex("""\b([0-9a-fA-F]{64})\b""")
    private val downloadHrefRegex = Regex("""href\s*=\s*["']([^"']*?/releases/download/[^"']+)["']""", RegexOption.IGNORE_CASE)
    private val htmlTagRegex = Regex("""<[^>]+>""")

    private const val WEB_USER_AGENT = "{{APP_NAME}}-Android/1.0"
    private const val API_USER_AGENT = "{{APP_NAME}}-Android-Updater"

    private data class CachedEntry(
        val release: GitHubReleaseResult,
        val etag: String?,
        val fetchedAtMs: Long
    )

    private val cacheByRepo = ConcurrentHashMap<String, CachedEntry>()

    suspend fun fetchLatestRelease(
        repoSlug: String = BuildConfig.GITHUB_REPO
    ): GitHubReleaseResult? {
        return when (val outcome = fetchLatestReleaseDetailed(repoSlug)) {
            is GitHubReleaseFetchResult.Success -> outcome.release
            is GitHubReleaseFetchResult.Failure -> null
        }
    }

    suspend fun fetchLatestReleaseDetailed(
        repoSlug: String = BuildConfig.GITHUB_REPO
    ): GitHubReleaseFetchResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug
            .trim()
            .removePrefix("https://github.com/")
            .trim('/')
            .ifBlank {
                BuildConfig.GITHUB_REPO
                    .trim()
                    .removePrefix("https://github.com/")
                    .trim('/')
            }
        if (!cleanSlug.contains('/')) {
            return@withContext GitHubReleaseFetchResult.Failure("Invalid GitHub repository: $cleanSlug")
        }

        val cached = cacheByRepo[cleanSlug]

        // 1. Try rate-limit-friendly REST endpoint first with ETag (304 consumes 0 API quota)
        val latestEndpoint = "https://api.github.com/repos/$cleanSlug/releases/latest"
        val apiResp = executeHttpGet(
            endpoint = latestEndpoint,
            accept = "application/vnd.github+json",
            userAgent = API_USER_AGENT,
            ifNoneMatch = cached?.etag,
            extraHeaders = mapOf("X-GitHub-Api-Version" to "2022-11-28")
        )

        var resolvedRelease: GitHubReleaseResult? = when {
            apiResp.code == 304 && cached != null -> cached.release
            apiResp.code in 200..299 && !apiResp.body.isNullOrBlank() -> parseReleaseJson(apiResp.body)
            else -> null
        }

        // If /releases/latest wasn't sufficient and REST wasn't rate-limited, try /releases?per_page=10
        if ((resolvedRelease == null || resolvedRelease.downloadUrl?.endsWith(".apk", ignoreCase = true) != true) &&
            apiResp.code !in setOf(403, 429)
        ) {
            val listEndpoint = "https://api.github.com/repos/$cleanSlug/releases?per_page=10"
            val listResp = executeHttpGet(
                endpoint = listEndpoint,
                accept = "application/vnd.github+json",
                userAgent = API_USER_AGENT,
                extraHeaders = mapOf("X-GitHub-Api-Version" to "2022-11-28")
            )
            if (listResp.code in 200..299 && !listResp.body.isNullOrBlank()) {
                resolvedRelease = parseReleasesArrayJson(listResp.body) ?: resolvedRelease
            }
        }

        // 2. Fallback to GitHub Web (/releases/latest + /releases/expanded_assets + /releases.atom)
        //    This bypasses api.github.com's 60 req/hr IP rate limit completely.
        if (resolvedRelease == null || resolvedRelease.downloadUrl?.substringBefore('?')?.endsWith(".apk", ignoreCase = true) != true) {
            val webResolved = fetchLatestViaGitHubWeb(cleanSlug)
            if (webResolved != null) {
                resolvedRelease = webResolved
            }
        }

        // 3. Final fallback to Atom feed if Web HTML lookup didn't return an APK release
        if (resolvedRelease == null || resolvedRelease.downloadUrl?.substringBefore('?')?.endsWith(".apk", ignoreCase = true) != true) {
            val atomResolved = fetchLatestViaAtomFeed(cleanSlug)
            if (atomResolved != null) {
                resolvedRelease = atomResolved
            }
        }

        if (resolvedRelease == null) {
            // If we have a recent cached release from this session, serve it rather than failing on transient rate-limit
            if (cached != null) {
                return@withContext GitHubReleaseFetchResult.Success(cached.release)
            }
            return@withContext GitHubReleaseFetchResult.Failure(
                message = when {
                    apiResp.code == 404 -> "No published GitHub releases found yet for $cleanSlug."
                    apiResp.code > 0 -> "Unable to read latest GitHub release right now (HTTP ${apiResp.code})."
                    else -> "Unable to reach GitHub. Check your internet connection."
                },
                httpCode = apiResp.code.takeIf { it > 0 }
            )
        }

        // Enrich SHA-256 from .sha256 asset if not already present inline
        val enriched = if (resolvedRelease.sha256Digest == null && !resolvedRelease.checksumAssetUrl.isNullOrBlank()) {
            val checksumDigest = fetchSha256FromChecksumAsset(
                url = resolvedRelease.checksumAssetUrl,
                targetApkName = resolvedRelease.apkAssetName
            )
            if (checksumDigest != null) resolvedRelease.copy(sha256Digest = checksumDigest) else resolvedRelease
        } else {
            resolvedRelease
        }

        cacheByRepo[cleanSlug] = CachedEntry(
            release = enriched,
            etag = apiResp.etag ?: cached?.etag,
            fetchedAtMs = System.currentTimeMillis()
        )

        GitHubReleaseFetchResult.Success(enriched)
    }

    private fun fetchLatestViaGitHubWeb(cleanSlug: String): GitHubReleaseResult? {
        val latestWebUrl = "https://github.com/$cleanSlug/releases/latest"
        val latestResp = executeHttpGet(
            endpoint = latestWebUrl,
            accept = "text/html,application/xhtml+xml",
            userAgent = WEB_USER_AGENT
        )
        if (latestResp.code !in 200..299 || latestResp.body.isNullOrBlank()) return null

        val encodedTagFromUrl = extractTagSegmentFromUrl(latestResp.finalUrl)
        val encodedTagFromHtml = extractTagSegmentFromHtml(latestResp.body, cleanSlug)
        val encodedTag = encodedTagFromUrl.ifBlank { encodedTagFromHtml }

        var expandedAssetsHtml: String? = null
        if (encodedTag.isNotBlank()) {
            val expandedUrl = "https://github.com/$cleanSlug/releases/expanded_assets/$encodedTag"
            val expandedResp = executeHttpGet(
                endpoint = expandedUrl,
                accept = "text/html,*/*",
                userAgent = WEB_USER_AGENT
            )
            if (expandedResp.code in 200..299) {
                expandedAssetsHtml = expandedResp.body
            }
        }

        return parseGitHubReleaseWebHtml(
            repoSlug = cleanSlug,
            releaseUrl = latestResp.finalUrl.ifBlank { latestWebUrl },
            releaseHtml = latestResp.body,
            expandedAssetsHtml = expandedAssetsHtml,
            encodedTagHint = encodedTag
        )
    }

    private fun fetchLatestViaAtomFeed(cleanSlug: String): GitHubReleaseResult? {
        val atomUrl = "https://github.com/$cleanSlug/releases.atom"
        val atomResp = executeHttpGet(
            endpoint = atomUrl,
            accept = "application/atom+xml,application/xml,text/xml",
            userAgent = WEB_USER_AGENT
        )
        if (atomResp.code !in 200..299 || atomResp.body.isNullOrBlank()) return null

        val entryMeta = parseFirstAtomEntryMeta(atomResp.body) ?: return null
        val encodedTag = encodePathSegmentPreservingSafeChars(entryMeta.tagName)
        val expandedAssetsHtml = if (encodedTag.isNotBlank()) {
            val expandedResp = executeHttpGet(
                endpoint = "https://github.com/$cleanSlug/releases/expanded_assets/$encodedTag",
                accept = "text/html,*/*",
                userAgent = WEB_USER_AGENT
            )
            if (expandedResp.code in 200..299) expandedResp.body else null
        } else {
            null
        }

        val assets = parseAssetsFromWebHtml(expandedAssetsHtml.orEmpty())
        val selectedApk = selectBestApkAsset(assets)
        val checksumAsset = assets.firstOrNull { asset ->
            val lower = asset.name.lowercase()
            lower.endsWith(".sha256") || lower.endsWith(".sha256sum") || lower == "checksums.txt"
        }

        val cleanVersion = resolveActualVersion(
            rawTag = entryMeta.tagName,
            releaseName = entryMeta.title,
            apkName = selectedApk?.name.orEmpty(),
            releaseBody = entryMeta.plainBody
        )
        if (cleanVersion.isBlank()) return null

        val sha256 = extractSha256FromBody(entryMeta.plainBody, selectedApk?.name)
        val highlights = entryMeta.plainBody
            .lines()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
            .filter { it.isNotBlank() && !it.startsWith("**Full Changelog**") }
            .take(6)

        return GitHubReleaseResult(
            tagName = entryMeta.tagName,
            version = cleanVersion,
            releaseName = entryMeta.title.ifBlank { "v$cleanVersion" },
            releaseDate = entryMeta.updatedDate.ifBlank { "Latest Release" },
            downloadUrl = selectedApk?.downloadUrl ?: entryMeta.linkUrl,
            apkAssetName = selectedApk?.name,
            apkSizeBytes = selectedApk?.sizeBytes ?: 0L,
            sha256Digest = sha256,
            checksumAssetUrl = checksumAsset?.downloadUrl,
            releasePageUrl = entryMeta.linkUrl,
            highlights = highlights,
            rawReleaseNotes = entryMeta.plainBody
        )
    }

    internal data class AtomEntryMeta(
        val tagName: String,
        val title: String,
        val updatedDate: String,
        val linkUrl: String,
        val plainBody: String
    )

    internal fun parseFirstAtomEntryMeta(atomXml: String): AtomEntryMeta? {
        val entryMatch = Regex("""<entry>([\s\S]*?)</entry>""", RegexOption.IGNORE_CASE).find(atomXml) ?: return null
        val entry = entryMatch.groupValues[1]

        val rawTitle = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
            .find(entry)?.groupValues?.getOrNull(1)?.let(::unescapeHtml).orEmpty().trim()
        val updatedRaw = Regex("""<updated>([^<]+)</updated>""", RegexOption.IGNORE_CASE)
            .find(entry)?.groupValues?.getOrNull(1).orEmpty().trim()
        val linkHref = Regex("""<link[^>]*href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(entry)?.groupValues?.getOrNull(1).orEmpty().trim()
        val idText = Regex("""<id>([^<]+)</id>""", RegexOption.IGNORE_CASE)
            .find(entry)?.groupValues?.getOrNull(1).orEmpty().trim()
        val contentHtml = Regex("""<content[^>]*>([\s\S]*?)</content>""", RegexOption.IGNORE_CASE)
            .find(entry)?.groupValues?.getOrNull(1)?.let(::unescapeHtml).orEmpty()

        val tagFromLink = extractTagSegmentFromUrl(linkHref)
        val tagFromId = idText.substringAfterLast('/').trim()
        val decodedTag = decodeUrlPathSegment(tagFromLink.ifBlank { tagFromId })

        val plainBody = stripHtmlToLines(contentHtml)
        return AtomEntryMeta(
            tagName = decodedTag,
            title = rawTitle,
            updatedDate = if (updatedRaw.length >= 10) updatedRaw.take(10) else "",
            linkUrl = linkHref,
            plainBody = plainBody
        )
    }

    internal fun parseGitHubReleaseWebHtml(
        repoSlug: String,
        releaseUrl: String,
        releaseHtml: String,
        expandedAssetsHtml: String? = null,
        encodedTagHint: String = ""
    ): GitHubReleaseResult? {
        val combinedAssetsHtml = buildString {
            append(expandedAssetsHtml.orEmpty())
            append('\n')
            append(releaseHtml)
        }
        val assets = parseAssetsFromWebHtml(combinedAssetsHtml)
        val selectedApk = selectBestApkAsset(assets)
        val checksumAsset = assets.firstOrNull { asset ->
            val lower = asset.name.lowercase()
            lower.endsWith(".sha256") || lower.endsWith(".sha256sum") || lower == "checksums.txt"
        }

        val encodedTag = encodedTagHint
            .ifBlank { extractTagSegmentFromUrl(releaseUrl) }
            .ifBlank { extractTagSegmentFromHtml(releaseHtml, repoSlug) }
            .ifBlank {
                selectedApk?.downloadUrl
                    ?.substringAfter("/releases/download/", "")
                    ?.substringBefore('/', "")
                    .orEmpty()
            }
        val decodedTag = decodeUrlPathSegment(encodedTag)

        val h1Title = Regex("""<h1[^>]*class="[^"]*d-inline[^"]*"[^>]*>([\s\S]*?)</h1>""", RegexOption.IGNORE_CASE)
            .find(releaseHtml)?.groupValues?.getOrNull(1)
            ?: Regex("""<title>Release\s+([\s\S]*?)\s+·""", RegexOption.IGNORE_CASE)
                .find(releaseHtml)?.groupValues?.getOrNull(1)
            ?: ""
        val releaseName = unescapeHtml(htmlTagRegex.replace(h1Title, "")).trim()

        val dateMatch = Regex("""<relative-time[^>]*datetime\s*=\s*["'](\d{4}-\d{2}-\d{2})""", RegexOption.IGNORE_CASE)
            .find(releaseHtml)?.groupValues?.getOrNull(1)
            ?: Regex("""datetime\s*=\s*["'](\d{4}-\d{2}-\d{2})""", RegexOption.IGNORE_CASE)
                .find(releaseHtml)?.groupValues?.getOrNull(1)
        val releaseDate = dateMatch ?: "Latest Release"

        val markdownStart = Regex("""<div[^>]*class="[^"]*markdown-body[^"]*"[^>]*>""", RegexOption.IGNORE_CASE)
            .find(releaseHtml)?.range?.last?.plus(1)
        val bodySlice = if (markdownStart != null && markdownStart < releaseHtml.length) {
            val tail = releaseHtml.substring(markdownStart, (markdownStart + 12_000).coerceAtMost(releaseHtml.length))
            val endMarkers = listOf("<include-fragment", "class=\"Box-footer", "id=\"release-assets")
            val cutIdx = endMarkers.mapNotNull { marker ->
                val pos = tail.indexOf(marker, ignoreCase = true)
                if (pos >= 0) pos else null
            }.minOrNull() ?: tail.length
            tail.substring(0, cutIdx)
        } else {
            ""
        }
        val plainBody = stripHtmlToLines(bodySlice)

        val cleanVersion = resolveActualVersion(
            rawTag = decodedTag,
            releaseName = releaseName,
            apkName = selectedApk?.name.orEmpty(),
            releaseBody = plainBody
        )
        if (cleanVersion.isBlank()) return null

        val sha256FromBody = extractSha256FromBody(plainBody, selectedApk?.name)
            ?: extractSha256FromBody(stripHtmlToLines(releaseHtml), selectedApk?.name)

        val highlights = plainBody
            .lines()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
            .filter {
                it.isNotBlank() &&
                    !it.startsWith("**Full Changelog**") &&
                    !it.startsWith("Full Changelog:", ignoreCase = true)
            }
            .take(6)

        val resolvedPageUrl = releaseUrl.takeIf { it.contains("/releases/tag/") }
            ?: if (encodedTag.isNotBlank()) "https://github.com/$repoSlug/releases/tag/$encodedTag" else releaseUrl

        return GitHubReleaseResult(
            tagName = decodedTag,
            version = cleanVersion,
            releaseName = releaseName.ifBlank { "v$cleanVersion" },
            releaseDate = releaseDate,
            downloadUrl = selectedApk?.downloadUrl ?: resolvedPageUrl,
            apkAssetName = selectedApk?.name,
            apkSizeBytes = selectedApk?.sizeBytes ?: 0L,
            sha256Digest = sha256FromBody,
            checksumAssetUrl = checksumAsset?.downloadUrl,
            releasePageUrl = resolvedPageUrl,
            highlights = highlights,
            rawReleaseNotes = plainBody
        )
    }

    internal fun parseAssetsFromWebHtml(html: String): List<GitHubReleaseAsset> {
        if (html.isBlank()) return emptyList()
        val seenUrls = linkedMapOf<String, GitHubReleaseAsset>()
        for (match in downloadHrefRegex.findAll(html)) {
            val rawHref = unescapeHtml(match.groupValues[1]).trim()
            if (rawHref.isBlank()) continue
            val fullUrl = when {
                rawHref.startsWith("https://") -> rawHref
                rawHref.startsWith("/") -> "https://github.com$rawHref"
                else -> "https://github.com/$rawHref"
            }
            val assetName = decodeUrlPathSegment(
                fullUrl.substringAfterLast('/').substringBefore('?')
            )
            if (assetName.isBlank()) continue

            // Inspect nearby HTML snippet after the anchor for file size (e.g. "18.4 MB")
            val snippetEnd = (match.range.last + 360).coerceAtMost(html.length)
            val nearbySnippet = html.substring(match.range.last, snippetEnd)
            val parsedSize = parseHumanFileSize(nearbySnippet)

            if (!seenUrls.containsKey(fullUrl)) {
                seenUrls[fullUrl] = GitHubReleaseAsset(
                    name = assetName,
                    downloadUrl = fullUrl,
                    sizeBytes = parsedSize
                )
            }
        }
        return seenUrls.values.toList()
    }

    private fun parseHumanFileSize(snippet: String): Long {
        val m = Regex("""(\d+(?:\.\d+)?)\s*(GB|MB|KB|Bytes)\b""", RegexOption.IGNORE_CASE).find(snippet)
            ?: return 0L
        val num = m.groupValues[1].toDoubleOrNull() ?: return 0L
        val mult = when (m.groupValues[2].uppercase()) {
            "GB" -> 1024L * 1024L * 1024L
            "MB" -> 1024L * 1024L
            "KB" -> 1024L
            else -> 1L
        }
        return (num * mult).toLong()
    }

    private fun extractTagSegmentFromUrl(url: String): String {
        val idx = url.indexOf("/releases/tag/")
        if (idx < 0) return ""
        return url.substring(idx + "/releases/tag/".length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
    }

    private fun extractTagSegmentFromHtml(html: String, repoSlug: String): String {
        val expandedRegex = Regex(
            """/${Regex.escape(repoSlug)}/releases/expanded_assets/([^"'?#\s>]+)""",
            RegexOption.IGNORE_CASE
        )
        expandedRegex.find(html)?.groupValues?.getOrNull(1)?.let { return it }

        val tagLinkRegex = Regex(
            """/${Regex.escape(repoSlug)}/releases/tag/([^"'?#\s>]+)""",
            RegexOption.IGNORE_CASE
        )
        return tagLinkRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun encodePathSegmentPreservingSafeChars(raw: String): String {
        if (raw.isBlank()) return ""
        val sb = StringBuilder(raw.length + 8)
        for (ch in raw) {
            when (ch) {
                '+' -> sb.append("%2B")
                ' ' -> sb.append("%20")
                '#' -> sb.append("%23")
                '?' -> sb.append("%3F")
                '%' -> sb.append("%25")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Percent-decodes URL path segments without converting `+` to a space.
     */
    internal fun decodeUrlPathSegment(encoded: String): String {
        if (!encoded.contains('%')) return encoded
        val bytes = ArrayList<Byte>(encoded.length)
        var i = 0
        while (i < encoded.length) {
            val ch = encoded[i]
            if (ch == '%' && i + 2 < encoded.length) {
                val hex = encoded.substring(i + 1, i + 3)
                val parsed = hex.toIntOrNull(16)
                if (parsed != null) {
                    bytes.add(parsed.toByte())
                    i += 3
                    continue
                }
            }
            val utf8 = ch.toString().toByteArray(Charsets.UTF_8)
            for (b in utf8) bytes.add(b)
            i++
        }
        return bytes.toByteArray().toString(Charsets.UTF_8)
    }

    private fun stripHtmlToLines(html: String): String {
        if (html.isBlank()) return ""
        val withLineBreaks = html
            .replace(Regex("""</?(?:p|li|br|h[1-6]|div|tr)[^>]*>""", RegexOption.IGNORE_CASE), "\n")
        return unescapeHtml(htmlTagRegex.replace(withLineBreaks, ""))
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }

    private fun unescapeHtml(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&#x2B;", "+")
            .replace("&#43;", "+")
            .replace("&nbsp;", " ")
    }

    private data class HttpResponsePayload(
        val code: Int,
        val body: String?,
        val finalUrl: String,
        val etag: String?
    )

    private fun executeHttpGet(
        endpoint: String,
        accept: String,
        userAgent: String,
        ifNoneMatch: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpResponsePayload {
        var currentUrl = endpoint
        for (hop in 0..6) {
            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                return HttpResponsePayload(-1, null, currentUrl, null)
            }
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(currentUrl).openConnection() as? HttpURLConnection)
                    ?: return HttpResponsePayload(-1, null, currentUrl, null)
                conn.requestMethod = "GET"
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 10_000
                conn.readTimeout = 12_000
                conn.setRequestProperty("Accept", accept)
                conn.setRequestProperty("User-Agent", userAgent)
                if (!ifNoneMatch.isNullOrBlank()) {
                    conn.setRequestProperty("If-None-Match", ifNoneMatch)
                }
                extraHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }

                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location.isNullOrBlank()) {
                        return HttpResponsePayload(code, null, currentUrl, null)
                    }
                    val resolvedRedirect = URL(URL(currentUrl), location).toString()
                    if (!resolvedRedirect.startsWith("https://", ignoreCase = true)) {
                        return HttpResponsePayload(-1, null, resolvedRedirect, null)
                    }
                    currentUrl = resolvedRedirect
                    continue
                }

                val etag = conn.getHeaderField("ETag")
                val body = if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
                conn.disconnect()
                return HttpResponsePayload(code, body, currentUrl, etag)
            } catch (_: Exception) {
                conn?.disconnect()
                return HttpResponsePayload(-1, null, currentUrl, null)
            }
        }
        return HttpResponsePayload(-1, null, currentUrl, null)
    }

    private fun fetchSha256FromChecksumAsset(url: String, targetApkName: String?): String? {
        val resp = executeHttpGet(
            endpoint = url,
            accept = "text/plain,*/*",
            userAgent = API_USER_AGENT
        )
        val text = resp.body
        if (resp.code !in 200..299 || text.isNullOrBlank()) return null
        val lines = text.lines()
        if (!targetApkName.isNullOrBlank()) {
            val matchingLine = lines.firstOrNull { it.contains(targetApkName, ignoreCase = true) }
            if (matchingLine != null) {
                standaloneSha256Regex.find(matchingLine)?.groupValues?.getOrNull(1)?.lowercase()?.let {
                    return it
                }
            }
        }
        return standaloneSha256Regex.find(text)?.groupValues?.getOrNull(1)?.lowercase()
    }

    internal fun parseReleasesArrayJson(jsonArrayText: String): GitHubReleaseResult? {
        val objects = splitTopLevelJsonObjects(jsonArrayText)
        val candidates = objects.mapNotNull { obj ->
            val isDraft = extractJsonBooleanField(obj, "draft") == true
            if (isDraft) null else parseReleaseJson(obj)
        }
        return candidates.firstOrNull { it.downloadUrl?.endsWith(".apk", ignoreCase = true) == true }
            ?: candidates.firstOrNull()
    }

    internal fun parseReleaseJson(jsonText: String): GitHubReleaseResult? {
        val rawTag = extractJsonStringField(jsonText, "tag_name")?.trim().orEmpty()
        val releaseName = extractJsonStringField(jsonText, "name")?.trim().orEmpty()
        val rawBody = extractJsonStringField(jsonText, "body").orEmpty()

        val publishedRaw = extractJsonStringField(jsonText, "published_at")?.trim().orEmpty()
        val releaseDate = if (publishedRaw.length >= 10) publishedRaw.take(10) else "Latest Release"
        val htmlUrl = extractJsonStringField(jsonText, "html_url")?.trim()?.takeIf { it.isNotBlank() }

        val assets = parseAssets(jsonText)
        val selectedApk = selectBestApkAsset(assets)
        val checksumAsset = assets.firstOrNull { asset ->
            val lower = asset.name.lowercase()
            lower.endsWith(".sha256") || lower.endsWith(".sha256sum") || lower == "checksums.txt"
        }

        val cleanVersion = resolveActualVersion(
            rawTag = rawTag,
            releaseName = releaseName,
            apkName = selectedApk?.name.orEmpty(),
            releaseBody = rawBody
        )
        if (cleanVersion.isBlank()) return null

        val sha256FromBody = extractSha256FromBody(rawBody, selectedApk?.name)
        val resolvedSha256 = selectedApk?.sha256Digest ?: sha256FromBody

        val bodyNotes = rawBody
            .lines()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
            .filter {
                it.isNotBlank() &&
                    !it.startsWith("**Full Changelog**") &&
                    !it.startsWith("#")
            }
            .take(6)

        return GitHubReleaseResult(
            tagName = rawTag,
            version = cleanVersion,
            releaseName = releaseName.ifBlank { "v$cleanVersion" },
            releaseDate = releaseDate,
            downloadUrl = selectedApk?.downloadUrl ?: htmlUrl,
            apkAssetName = selectedApk?.name,
            apkSizeBytes = selectedApk?.sizeBytes ?: 0L,
            sha256Digest = resolvedSha256,
            checksumAssetUrl = checksumAsset?.downloadUrl,
            releasePageUrl = htmlUrl,
            highlights = bodyNotes,
            rawReleaseNotes = rawBody.trim()
        )
    }

    internal fun selectBestApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        val apkAssets = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) ||
                it.downloadUrl.substringBefore('?').endsWith(".apk", ignoreCase = true)
        }
        if (apkAssets.isEmpty()) return null
        val appNameLower = "{{APP_NAME}}".lowercase()
        return apkAssets.maxByOrNull { asset ->
            val nameLower = asset.name.lowercase()
            var score = 0
            if (appNameLower.isNotBlank() && nameLower.contains(appNameLower)) score += 100
            if (nameLower.contains("release")) score += 30
            if (nameLower.contains("signed")) score += 10
            if (nameLower.contains("debug")) score -= 60
            if (nameLower.contains("unsigned")) score -= 50
            score
        }
    }

    internal fun resolveActualVersion(
        rawTag: String,
        releaseName: String = "",
        apkName: String = "",
        releaseBody: String = ""
    ): String {
        val tagCandidate = extractActualVersion(rawTag)
        if (tagCandidate.isNotBlank() && tagCandidate.count { it == '.' } >= 2) {
            return tagCandidate
        }
        val nameCandidate = extractActualVersion(releaseName)
        if (nameCandidate.isNotBlank() && nameCandidate.count { it == '.' } >= 2) {
            return nameCandidate
        }
        val apkCandidate = extractActualVersion(apkName)
        if (apkCandidate.isNotBlank() && apkCandidate.count { it == '.' } >= 2) {
            return apkCandidate
        }
        val bodyCandidate = extractActualVersion(
            releaseBody.lines().firstOrNull {
                it.contains("version", ignoreCase = true)
            }.orEmpty()
        )
        val nonRandomTag = tagCandidate.takeUnless { isRandomPushFraction(it) }.orEmpty()
        return listOf(nonRandomTag, nameCandidate, apkCandidate, bodyCandidate, tagCandidate)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
    }

    private fun isRandomPushFraction(versionText: String): Boolean {
        val parts = versionText.split('.')
        if (parts.size != 2) return false
        val major = parts[0].toIntOrNull() ?: return false
        val minor = parts[1].toIntOrNull() ?: return false
        return major == 0 && minor in 50..95
    }

    /**
     * Extracts the comparable numeric app version from tags that may include leading letters/plus
     * signs or random push `+0.55..+0.85` metadata (e.g., `v1.0.12+0.67`, `+v1.0.12+0.67`,
     * `a+0.72+1.0.12`, `p+1.0.11+.74`, `+0.68-1.0.12`, `v1.2.0`).
     */
    fun extractActualVersion(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""

        val segments = trimmed.split('+', ' ', '\t')
            .map { it.trim() }
            .filter { it.isNotBlank() }

        for (segment in segments) {
            semanticVersionRegex.find(segment)?.groupValues?.getOrNull(1)?.let { return it }
        }
        semanticVersionRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }

        val twoPartCandidates = segments.mapNotNull { segment ->
            fallbackVersionRegex.find(segment)?.groupValues?.getOrNull(1)
        }
        twoPartCandidates.firstOrNull { !isRandomPushFraction(it) }?.let { return it }
        twoPartCandidates.firstOrNull()?.let { return it }

        fallbackVersionRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }

        val firstDigitIdx = trimmed.indexOfFirst { it.isDigit() }
        if (firstDigitIdx < 0) return ""
        return trimmed.substring(firstDigitIdx)
            .substringBefore('+')
            .substringBefore('-')
            .takeWhile { it.isDigit() || it == '.' }
            .trimEnd('.')
    }

    fun isNewerVersion(remote: String, installed: String): Boolean {
        val cleanRemote = extractActualVersion(remote).ifBlank { remote.trim() }
        val cleanInstalled = extractActualVersion(installed).ifBlank { installed.trim() }
        val rParts = cleanRemote.split(".").filter { it.isNotBlank() }.map {
            it.takeWhile(Char::isDigit).toIntOrNull() ?: 0
        }
        val iParts = cleanInstalled.split(".").filter { it.isNotBlank() }.map {
            it.takeWhile(Char::isDigit).toIntOrNull() ?: 0
        }
        if (rParts.isEmpty() || iParts.isEmpty()) return false
        val maxLen = maxOf(rParts.size, iParts.size)
        for (idx in 0 until maxLen) {
            val r = rParts.getOrElse(idx) { 0 }
            val i = iParts.getOrElse(idx) { 0 }
            if (r > i) return true
            if (r < i) return false
        }
        return false
    }

    private fun extractSha256FromBody(body: String, targetApkName: String?): String? {
        if (body.isBlank()) return null
        if (!targetApkName.isNullOrBlank()) {
            val line = body.lines().firstOrNull { it.contains(targetApkName, ignoreCase = true) }
            if (line != null) {
                standaloneSha256Regex.find(line)?.groupValues?.getOrNull(1)?.lowercase()?.let { return it }
            }
        }
        labeledSha256Regex.find(body)?.groupValues?.getOrNull(1)?.lowercase()?.let { return it }
        return null
    }

    private fun parseAssets(jsonText: String): List<GitHubReleaseAsset> {
        val assetsKeyMatch = Regex(""""assets"\s*:\s*\[""").find(jsonText) ?: return emptyList()
        val arrayStart = assetsKeyMatch.range.last
        val arrayBody = extractBalancedBracketSlice(jsonText, arrayStart, '[', ']') ?: return emptyList()
        val assetObjects = splitTopLevelJsonObjects(arrayBody)

        return assetObjects.mapNotNull { assetJson ->
            val downloadUrl = extractJsonStringField(assetJson, "browser_download_url")?.trim()
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = extractJsonStringField(assetJson, "name")?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: downloadUrl.substringAfterLast('/').substringBefore('?')
            val sizeBytes = extractJsonLongField(assetJson, "size") ?: 0L
            val rawDigest = extractJsonStringField(assetJson, "digest")?.trim()
            val sha256 = rawDigest
                ?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
                ?.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }
                ?.lowercase()

            GitHubReleaseAsset(
                name = name,
                downloadUrl = downloadUrl,
                sizeBytes = sizeBytes,
                sha256Digest = sha256
            )
        }
    }

    private fun splitTopLevelJsonObjects(jsonArray: String): List<String> {
        val objects = mutableListOf<String>()
        var inString = false
        var escaped = false
        var depth = 0
        var objStart = -1

        for (i in jsonArray.indices) {
            val ch = jsonArray[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (inString) continue

            if (ch == '{') {
                if (depth == 0) objStart = i
                depth++
            } else if (ch == '}') {
                depth--
                if (depth == 0 && objStart >= 0) {
                    objects.add(jsonArray.substring(objStart, i + 1))
                    objStart = -1
                }
            }
        }
        return objects
    }

    private fun extractBalancedBracketSlice(text: String, startIdx: Int, open: Char, close: Char): String? {
        if (startIdx !in text.indices || text[startIdx] != open) return null
        var inString = false
        var escaped = false
        var depth = 0
        for (i in startIdx until text.length) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (inString) continue
            if (ch == open) depth++
            else if (ch == close) {
                depth--
                if (depth == 0) return text.substring(startIdx, i + 1)
            }
        }
        return null
    }

    private fun extractJsonLongField(json: String, fieldName: String): Long? {
        val match = Regex(""""${Regex.escape(fieldName)}"\s*:\s*(\d+)""").find(json) ?: return null
        return match.groupValues.getOrNull(1)?.toLongOrNull()
    }

    private fun extractJsonBooleanField(json: String, fieldName: String): Boolean? {
        val match = Regex(""""${Regex.escape(fieldName)}"\s*:\s*(true|false)""").find(json) ?: return null
        return match.groupValues.getOrNull(1)?.toBooleanStrictOrNull()
    }

    private fun extractJsonStringField(json: String, fieldName: String): String? =
        extractAllJsonStringFields(json, fieldName).firstOrNull()

    private fun extractAllJsonStringFields(json: String, fieldName: String): List<String> {
        val results = mutableListOf<String>()
        val keyPattern = Regex(""""${Regex.escape(fieldName)}"\s*:\s*"""")
        for (match in keyPattern.findAll(json)) {
            var idx = match.range.last + 1
            val sb = StringBuilder()
            while (idx < json.length) {
                val ch = json[idx]
                if (ch == '"') break
                if (ch == '\\' && idx + 1 < json.length) {
                    val next = json[idx + 1]
                    when (next) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        '\\' -> sb.append('\\')
                        '"' -> sb.append('"')
                        '/' -> sb.append('/')
                        'u' -> {
                            if (idx + 5 < json.length) {
                                val hex = json.substring(idx + 2, idx + 6)
                                val codePoint = hex.toIntOrNull(16)
                                if (codePoint != null) {
                                    sb.append(codePoint.toChar())
                                    idx += 6
                                    continue
                                }
                            }
                            sb.append('u')
                        }
                        else -> sb.append(next)
                    }
                    idx += 2
                } else {
                    sb.append(ch)
                    idx++
                }
            }
            results.add(sb.toString())
        }
        return results
    }
}
