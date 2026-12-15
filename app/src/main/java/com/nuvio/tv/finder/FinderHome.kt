package com.nuvio.tv.finder

import com.nuvio.tv.finder.api.*
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException

internal class Revoked : IOException()

internal class FinderHome(
    private val api: FinderApi,
    private val read: () -> String?,
    private val save: (String?) -> Unit
) {
    private suspend fun pair(display: (PairCode) -> Unit): String {
        while (true) {
            val code = api.code()
            display(code)
            while (true) {
                delay(code.interval.coerceAtLeast(1) * 1000)
                val response = api.poll("Bearer ${code.pollToken}")
                when (response.code()) {
                    202 -> continue
                    410 -> break
                    200 -> return requireNotNull(response.body()?.deviceToken).also(save)
                    else -> throw HttpException(response)
                }
            }
        }
    }

    private suspend fun <T> authorized(block: suspend () -> T): T = try {
        block()
    } catch (error: HttpException) {
        if (error.code() != 401) throw error
        save(null)
        throw Revoked()
    }

    suspend fun open(display: (PairCode) -> Unit): Household {
        val token = read() ?: pair(display)
        return authorized { api.profiles("Bearer $token") }
    }

    suspend fun rows(profiles: List<FinderProfile>): List<Shelf> = authorized {
        require(profiles.isNotEmpty())
        val bearer = "Bearer " + (read() ?: throw Revoked())
        val session = if (profiles.size > 1) {
            api.session(bearer, mapOf("attendees" to profiles.map { it.person }))
        } else null
        val eligible = session?.films?.associateBy { it.id }.orEmpty()
        buildList {
            if (session != null) {
                add(Shelf("Sessão em grupo", session.films.map { it.copy(session = session.session) }))
            }
            for (profile in profiles) {
                val shelves = api.shelves(bearer, mapOf("person" to profile.person)).shelves
                for (shelf in shelves) {
                    if (shelf.films.isEmpty()) continue
                    if (session == null) add(shelf)
                    else add(Shelf("${profile.name} · ${shelf.title}", shelf.films.map {
                        if (it.id in eligible) it.copy(session = session.session) else it
                    }))
                }
            }
        }
    }
}
