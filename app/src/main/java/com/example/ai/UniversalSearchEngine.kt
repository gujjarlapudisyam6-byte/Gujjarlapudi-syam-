package com.example.ai

import android.util.Log
import com.example.data.AssistantLanguage
import com.example.data.PlatformSearchSection
import com.example.data.SafeUrlValidator
import com.example.data.SearchPlatform
import com.example.data.SearchResultItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Tool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

private const val SEARCH_TAG = "UniversalSearchEngine"
private const val SEARCH_TIMEOUT_MS = 35_000L

data class GroundedWebSource(
    val title: String,
    val uri: String,
    val snippet: String = "",
)

data class GroundedSearchResponse(
    val summaryText: String,
    val sources: List<GroundedWebSource>,
    val webSearchQueries: List<String>,
)

interface GroundedSearchTransport {
    suspend fun executeGroundedSearch(
        modelName: String,
        prompt: String,
    ): GroundedSearchResponse
}

class FirebaseGroundedSearchTransport : GroundedSearchTransport {
    private val primarySearchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            tools = listOf(Tool.googleSearch()),
        )
    }

    private val fallbackSearchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            tools = listOf(Tool.googleSearch()),
        )
    }

    override suspend fun executeGroundedSearch(
        modelName: String,
        prompt: String,
    ): GroundedSearchResponse {
        val model = if (modelName == FALLBACK_MODEL_NAME) fallbackSearchModel else primarySearchModel
        val response = model.generateContent(prompt)
        val summaryText = response.text.orEmpty().trim()
        val candidate = response.candidates.firstOrNull()
        val grounding = candidate?.groundingMetadata

        val chunks = grounding?.groundingChunks.orEmpty()
        val supports = grounding?.groundingSupports.orEmpty()
        val queries = grounding?.webSearchQueries.orEmpty()

        // Map chunk index -> grounded description text from groundingSupports
        val snippetByChunkIndex = mutableMapOf<Int, String>()
        for (support in supports) {
            val segText = support.segment?.text?.trim().orEmpty()
            if (segText.isEmpty()) continue
            for (idx in support.groundingChunkIndices) {
                if (!snippetByChunkIndex.containsKey(idx)) {
                    snippetByChunkIndex[idx] = segText
                }
            }
        }

        val sources = chunks.mapIndexedNotNull { index, chunk ->
            val web = chunk.web ?: return@mapIndexedNotNull null
            val uri = web.uri?.trim().orEmpty()
            if (uri.isEmpty()) return@mapIndexedNotNull null
            val title = web.title?.trim().orEmpty()
                .ifBlank { SafeUrlValidator.extractHost(uri).ifBlank { "Web Result" } }
            val snippet = snippetByChunkIndex[index].orEmpty()
            GroundedWebSource(
                title = title,
                uri = uri,
                snippet = snippet,
            )
        }

        return GroundedSearchResponse(
            summaryText = summaryText,
            sources = sources,
            webSearchQueries = queries,
        )
    }
}

class UniversalSearchEngine(
    private val transport: GroundedSearchTransport = FirebaseGroundedSearchTransport(),
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) },
    private val timeoutMs: Long = SEARCH_TIMEOUT_MS,
) {

    /**
     * Executes real live grounded web searches across one or more platforms in parallel.
     * Never synthesizes or displays fake search results.
     */
    suspend fun searchAcrossPlatforms(
        query: String,
        platforms: List<SearchPlatform>,
        language: AssistantLanguage,
    ): List<PlatformSearchSection> = coroutineScope {
        val targetPlatforms = platforms.distinct().ifEmpty { listOf(SearchPlatform.GOOGLE) }
        targetPlatforms.map { platform ->
            async {
                searchSinglePlatform(query = query, platform = platform, language = language)
            }
        }.awaitAll()
    }

    /**
     * Uses real live search to locate public Instagram accounts matching a person's name.
     */
    suspend fun searchInstagramProfiles(nameQuery: String): List<SearchResultItem> {
        val cleaned = nameQuery.trim()
        if (cleaned.isEmpty()) return emptyList()
        val section = searchSinglePlatform(
            query = "$cleaned official profile",
            platform = SearchPlatform.INSTAGRAM,
            language = AssistantLanguage.EN,
        )
        return section.items.take(5)
    }

    private suspend fun searchSinglePlatform(
        query: String,
        platform: SearchPlatform,
        language: AssistantLanguage,
    ): PlatformSearchSection {
        val cleanedQuery = query.trim()
        val directUrl = platform.buildSearchUrl(cleanedQuery)
        val prompt = buildSearchPrompt(cleanedQuery, platform, language)

        val models = listOf(PRIMARY_MODEL_NAME, FALLBACK_MODEL_NAME)
        var lastError: Throwable? = null

        for ((modelIdx, modelName) in models.withIndex()) {
            val attempts = if (modelIdx == 0) 2 else 2
            for (attempt in 0 until attempts) {
                if (attempt > 0) {
                    delayFn(900L * attempt)
                }
                try {
                    val raw = withTimeout(timeoutMs) {
                        transport.executeGroundedSearch(modelName = modelName, prompt = prompt)
                    }
                    return mapGroundedResponseToSection(
                        platform = platform,
                        query = cleanedQuery,
                        directUrl = directUrl,
                        raw = raw,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: TimeoutCancellationException) {
                    lastError = e
                    safeLogW("Search timed out on $modelName for ${platform.displayName}")
                } catch (e: Exception) {
                    lastError = e
                    val kind = DhoniAiEngine.classifyFailure(e)
                    safeLogW("Search failed (${kind.name}) on $modelName for ${platform.displayName}", e)
                    if (!kind.isRetryable) {
                        return PlatformSearchSection(
                            platform = platform,
                            query = cleanedQuery,
                            summary = "",
                            items = emptyList(),
                            searchQueriesUsed = emptyList(),
                            directSearchUrl = directUrl,
                            errorMessage = DhoniAiEngine.toFriendlyErrorMessage(kind),
                        )
                    }
                }
            }
        }

        val finalKind = lastError?.let { DhoniAiEngine.classifyFailure(it) } ?: AiFailureKind.UNKNOWN
        return PlatformSearchSection(
            platform = platform,
            query = cleanedQuery,
            summary = "",
            items = emptyList(),
            searchQueriesUsed = emptyList(),
            directSearchUrl = directUrl,
            errorMessage = DhoniAiEngine.toFriendlyErrorMessage(finalKind),
        )
    }

    internal fun mapGroundedResponseToSection(
        platform: SearchPlatform,
        query: String,
        directUrl: String,
        raw: GroundedSearchResponse,
    ): PlatformSearchSection {
        val seenUrls = HashSet<String>()
        val verifiedItems = mutableListOf<SearchResultItem>()

        for (source in raw.sources) {
            val url = source.uri.trim()
            if (!SafeUrlValidator.isSafeExternalUrl(url)) continue
            if (!seenUrls.add(url)) continue

            val host = SafeUrlValidator.extractHost(url)
            val displayDomain = when {
                host.contains("vertexaisearch.cloud.google.com") -> platform.siteDomain ?: "google.com"
                host.isNotBlank() -> host
                else -> platform.siteDomain ?: "web"
            }

            val thumbnail = SafeUrlValidator.resolveThumbnailUrl(
                rawUrl = url,
                fallbackDomain = platform.siteDomain,
            )

            verifiedItems.add(
                SearchResultItem(
                    title = source.title.take(140),
                    url = url,
                    description = source.snippet.take(220),
                    domain = displayDomain,
                    thumbnailUrl = thumbnail,
                    platform = platform,
                )
            )
            if (verifiedItems.size >= 8) break
        }

        val summary = raw.summaryText
            .replace(Regex("\\[\\[ACTION:[^\\]]+\\]\\]"), "")
            .trim()
            .take(550)

        return PlatformSearchSection(
            platform = platform,
            query = query,
            summary = summary,
            items = verifiedItems,
            searchQueriesUsed = raw.webSearchQueries.take(4),
            directSearchUrl = directUrl,
            errorMessage = null,
        )
    }

    private fun buildSearchPrompt(
        query: String,
        platform: SearchPlatform,
        language: AssistantLanguage,
    ): String {
        val langNote = when (language) {
            AssistantLanguage.TE -> "Write the 2-sentence summary in natural Telugu."
            AssistantLanguage.HI -> "Write the 2-sentence summary in natural Hindi."
            else -> "Write a crisp 2-sentence summary in clear English."
        }
        val platformDirective = when (platform) {
            SearchPlatform.YOUTUBE -> "Use Google Search to find real YouTube videos matching \"$query\" (prioritize site:youtube.com watch or shorts results)."
            SearchPlatform.INSTAGRAM -> "Use Google Search to find real public Instagram reels, posts, or accounts matching \"$query\" (prioritize site:instagram.com results)."
            SearchPlatform.FACEBOOK -> "Use Google Search to find real public Facebook pages, videos, or posts matching \"$query\" (prioritize site:facebook.com results)."
            SearchPlatform.SNAPCHAT -> "Use Google Search to find real public Snapchat Spotlight, profiles, or public pages matching \"$query\" (prioritize site:snapchat.com results)."
            SearchPlatform.X -> "Use Google Search to find real public X (Twitter) posts, threads, or accounts matching \"$query\" (prioritize site:x.com results)."
            SearchPlatform.PINTEREST -> "Use Google Search to find real Pinterest pins, boards, or ideas matching \"$query\" (prioritize site:pinterest.com results)."
            SearchPlatform.GOOGLE -> "Use Google Search to find the most relevant, up-to-date web results for \"$query\"."
        }
        return "$platformDirective Only reference real pages returned by Google Search — never invent URLs or results. $langNote"
    }

    private fun safeLogW(message: String, error: Throwable? = null) {
        try {
            if (error != null) Log.w(SEARCH_TAG, message, error) else Log.w(SEARCH_TAG, message)
        } catch (_: RuntimeException) {
            // Unit test JVM environment
        }
    }
}
