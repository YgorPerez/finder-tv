package com.nuvio.tv.finder.watch

import com.squareup.moshi.JsonClass
import java.io.IOException

@JsonClass(generateAdapter = true)
internal data class Viewer(val person: String, val rating: Int? = null)

@JsonClass(generateAdapter = true)
internal data class Viewing(val film: String, val viewers: List<Viewer>, val day: String? = null)

internal class FinderWatch(
    private val film: String,
    private val group: List<Viewer>,
    private val enqueue: (Viewing) -> Unit,
    private val today: () -> String = { java.time.LocalDate.now().toString() }
) {
    private var day: String? = null
    private var index = -1
    val next: String? get() = group.getOrNull(index)?.person

    fun progress(id: String, percent: Double, credits: Double?) {
        if (id != film || index != -1) return
        if (percent > 90.0 || (credits != null && credits > 0 && percent >= credits)) {
            index = 0
            day = today()
            enqueue(Viewing(film, group, day))
        }
    }

    fun answer(person: String, rating: Int?) {
        if (person != next) return
        if (rating != null) {
            require(rating in 1..10)
            enqueue(Viewing(film, listOf(Viewer(person, rating)), day))
        }
        index++
    }
}

// Confined to one dispatcher. New answers can be persisted while the head is in flight.
internal class WatchQueue(initial: List<Viewing>, private val save: (List<Viewing>) -> Unit) {
    private val pending = ArrayDeque(initial)

    fun add(viewing: Viewing) {
        pending.addLast(viewing)
        save(pending.toList())
    }

    suspend fun drain(post: suspend (Viewing) -> Int): Boolean {
        while (pending.isNotEmpty()) {
            val status = try {
                post(pending.first())
            } catch (_: IOException) {
                return false
            }
            if (status >= 500 || status == 408 || status == 429) return false
            pending.removeFirst()
            save(pending.toList())
        }
        return true
    }
}
