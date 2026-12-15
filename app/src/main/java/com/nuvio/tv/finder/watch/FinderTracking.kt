package com.nuvio.tv.finder.watch

import com.nuvio.tv.core.profile.ProtectedProfilePreferences
import com.nuvio.tv.core.tracking.PlaybackProgressTracker
import com.nuvio.tv.finder.api.FinderApi
import com.nuvio.tv.finder.api.FinderProfile
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import okio.ByteString.Companion.encodeUtf8

@Module
@InstallIn(SingletonComponent::class)
object FinderTrackingModule {
    @Provides
    @IntoSet
    fun tracker(): PlaybackProgressTracker = FinderTracking
}

internal object FinderTracking : PlaybackProgressTracker {
    private var playback: FinderWatch? = null
    private var names = emptyMap<String, String>()
    val question = MutableStateFlow<Pair<String, String>?>(null)

    fun reset() {
        playback = null
        names = emptyMap()
        question.value = null
    }

    fun start(film: String, profiles: List<FinderProfile>) {
        names = profiles.associate { it.person to it.name }
        playback = FinderWatch(film, names.keys.map { Viewer(it) }, WatchDelivery::enqueue)
        question.value = null
    }

    override fun progress(contentId: String, percent: Double, creditsPercent: Double?) {
        playback?.progress(contentId, percent, creditsPercent)
        showNext()
    }

    fun answer(person: String, rating: Int?) {
        playback?.answer(person, rating)
        showNext()
    }

    private fun showNext() {
        question.value = playback?.next?.let { it to names.getValue(it) }
    }
}

@JsonClass(generateAdapter = true)
internal data class PendingViewings(val pairing: String, val entries: List<Viewing>)

// The player can disappear while offline. Own delivery for the process lifetime and
// restore the encrypted backlog on the next launch, only for the same device grant.
internal object WatchDelivery {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val adapter by lazy { Moshi.Builder().build().adapter(PendingViewings::class.java) }
    private var pairing: String? = null
    private var queue: WatchQueue? = null
    private var worker: Job? = null
    private var send: (suspend (Viewing) -> Int)? = null

    fun connect(api: FinderApi, store: ProtectedProfilePreferences, token: String?) {
        scope.launch {
            val id = token?.encodeUtf8()?.sha256()?.hex()
            if (id == pairing && id != null) return@launch
            worker?.cancel()
            worker = null
            pairing = id
            queue = null
            send = null
            if (id == null) {
                runCatching { store.write(1, null) }
                return@launch
            }
            val saved = runCatching { store.read(1)?.let { adapter.fromJson(it) } }.getOrNull()
            queue = WatchQueue(saved?.takeIf { it.pairing == id }?.entries.orEmpty()) { entries ->
                // Storage failure must not prevent delivery from memory.
                runCatching {
                    store.write(1, if (entries.isEmpty()) null else adapter.toJson(PendingViewings(id, entries)))
                }
            }
            send = { api.watched("Bearer $token", it).code() }
            flush()
        }
    }

    fun enqueue(viewing: Viewing) {
        scope.launch {
            queue?.add(viewing)
            flush()
        }
    }

    private fun flush() {
        val pending = queue ?: return
        val post = send ?: return
        if (worker?.isActive == true) return
        worker = scope.launch {
            var waitMs = 5_000L
            while (!pending.drain(post)) {
                delay(waitMs)
                waitMs = (waitMs * 2).coerceAtMost(300_000L)
            }
        }
    }
}
