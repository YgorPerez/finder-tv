package com.nuvio.tv.finder.play

import com.nuvio.tv.core.debrid.StreamTextSizeParser
import com.nuvio.tv.core.streams.StreamRankingFacts
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState

/** The TV's quality setting: highest resolution, HDR or not, and a size cap (0 is none). */
data class FinderQualityPreference(
    val maxResolution: Int = 2160,
    val hdr: Boolean = true,
    val maxSizeGb: Double = 0.0
)

/** Audio languages from the Perfil de reprodução, in Finder codes (`pt-BR`, `en`). */
data class FinderAudioPreference(val preferred: String, val fallback: String)

enum class FinderCacheState { CACHED, UNKNOWN, NOT_CACHED }

/** What the ranking reads from a stream, parsed once. */
data class FinderStreamFacts(
    val cache: FinderCacheState,
    val resolution: Int,
    val hdr: Boolean,
    val languages: Set<String>,
    val sizeBytes: Long?,
    val seeders: Int?
) {
    companion object {
        private val CACHED_TAG = Regex("""\[(?:RD|TB|PM|AD|DL|ED|OC|EN|PKP)\+]|⚡""", RegexOption.IGNORE_CASE)
        private val DOWNLOAD_TAG = Regex("""\[(?:RD|TB|PM|AD|DL|ED|OC|EN|PKP) download]""", RegexOption.IGNORE_CASE)
        private val SEEDERS = Regex("""(?:👤|👥|seeders?:?)\s*(\d+)""", RegexOption.IGNORE_CASE)
        private val PORTUGUESE = Regex("""(?<![a-z])(?:dublado|dublada|dub|nacional|pt-br|brazilian)(?![a-z])""", RegexOption.IGNORE_CASE)
        private val FLAGS = mapOf(
            "🇧🇷" to "pt", "🇵🇹" to "pt", "🇬🇧" to "en", "🇺🇸" to "en", "🇪🇸" to "es", "🇲🇽" to "es",
            "🇫🇷" to "fr", "🇩🇪" to "de", "🇮🇹" to "it", "🇯🇵" to "ja", "🇰🇷" to "ko", "🇨🇳" to "zh",
            "🇷🇺" to "ru", "🇮🇳" to "hi", "🇸🇦" to "ar"
        )

        fun of(stream: Stream): FinderStreamFacts {
            val text = listOfNotNull(stream.name, stream.title, stream.description, stream.behaviorHints?.filename)
                .joinToString("\n")
            val release = StreamRankingFacts.parse(
                stream.behaviorHints?.filename ?: listOfNotNull(stream.title, stream.description).joinToString(" ")
            )
            val resolution = release.resolution.takeIf { it > 0 }
                ?: StreamRankingFacts.parse(text).resolution
            val languages = buildSet {
                addAll(StreamRankingFacts.languagesOf(text))
                if (PORTUGUESE.containsMatchIn(text)) add("pt")
                FLAGS.forEach { (flag, language) -> if (text.contains(flag)) add(language) }
            }
            return FinderStreamFacts(
                cache = cacheOf(stream, text),
                resolution = resolution,
                hdr = release.visual.any { it == "HDR" || it == "DV" },
                languages = languages,
                sizeBytes = StreamTextSizeParser.effectiveSizeBytes(stream),
                seeders = SEEDERS.find(text)?.groupValues?.get(1)?.toIntOrNull()
            )
        }

        private fun cacheOf(stream: Stream, text: String): FinderCacheState {
            when (stream.debridCacheStatus?.state) {
                StreamDebridCacheState.CACHED -> return FinderCacheState.CACHED
                StreamDebridCacheState.NOT_CACHED -> return FinderCacheState.NOT_CACHED
                else -> Unit
            }
            when (stream.clientResolve?.isCached) {
                true -> return FinderCacheState.CACHED
                false -> return FinderCacheState.NOT_CACHED
                null -> Unit
            }
            return when {
                DOWNLOAD_TAG.containsMatchIn(text) -> FinderCacheState.NOT_CACHED
                CACHED_TAG.containsMatchIn(text) -> FinderCacheState.CACHED
                else -> FinderCacheState.UNKNOWN
            }
        }
    }
}

/**
 * The Finder's order for autoplay (#1815): cached on the debrid first, then the TV's quality
 * (inside its caps, resolution, HDR), then the audio language of the profile, then seeders and
 * size. Equal streams keep the order they arrived in.
 */
class FinderStreamRanking(
    private val quality: FinderQualityPreference,
    private val audio: FinderAudioPreference
) {
    private val preferred = baseLanguage(audio.preferred)
    private val fallback = baseLanguage(audio.fallback)

    fun <T> order(items: List<T>, facts: (T) -> FinderStreamFacts): List<T> {
        val keyed = items.mapIndexed { index, item -> Triple(index, item, facts(item)) }
        return keyed.sortedWith(
            compareBy<Triple<Int, T, FinderStreamFacts>> { it.third.cache.ordinal }
                .thenBy { overCap(it.third) }
                .thenByDescending { it.third.resolution }
                .thenBy { if (it.third.hdr == quality.hdr) 0 else 1 }
                .thenBy { languageRank(it.third.languages) }
                .thenByDescending { it.third.seeders ?: -1 }
                .thenByDescending { it.third.sizeBytes ?: -1L }
                .thenBy { it.first }
        ).map { it.second }
    }

    fun orderStreams(streams: List<Stream>): List<Stream> = order(streams, FinderStreamFacts::of)

    /** 0 inside the caps, 1 only too big, 2 above the resolution: closest to the setting first. */
    private fun overCap(facts: FinderStreamFacts): Int = when {
        facts.resolution > quality.maxResolution -> 2
        quality.maxSizeGb > 0 && (facts.sizeBytes ?: 0L) > quality.maxSizeGb * GIB -> 1
        else -> 0
    }

    private fun languageRank(languages: Set<String>): Int = when {
        preferred in languages -> 0
        "multi" in languages || "dual" in languages -> 1
        fallback in languages -> 2
        languages.isEmpty() -> 3
        else -> 4
    }

    private companion object {
        const val GIB = 1024.0 * 1024.0 * 1024.0
        fun baseLanguage(code: String) = code.substringBefore('-').lowercase()
    }
}

/**
 * The order autoplay follows while Finder playback is active. [StreamAutoPlaySelector] reads it
 * for the first pick and for every fallback, so both walk the same list.
 */
object FinderStreamOrder {
    @Volatile
    var ranking: FinderStreamRanking? = null

    fun apply(streams: List<Stream>): List<Stream> = ranking?.orderStreams(streams) ?: streams
}
